package com.example.criptotrader.data.repository

import androidx.lifecycle.LiveData
import com.example.criptotrader.data.database.dao.CryptoDao
import com.example.criptotrader.data.database.entity.CryptoEntity
import com.example.criptotrader.data.network.CryptoApiService
import com.example.criptotrader.data.network.model.toCryptoEntity
import com.example.criptotrader.data.network.ExchangeApiService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.*

/**
 * Repositório para gerenciar dados de criptomoedas
 * Atua como intermediário entre a API e o banco de dados local
 */
class CryptoRepository(private val cryptoDao: CryptoDao) {
    
    // Instância do serviço de API
    private val apiService = CryptoApiService.create()
    private val exchangeApi = ExchangeApiService.create(
        apiKeyProvider = { "" },
        apiSecretProvider = { "" },
        baseUrlProvider = { ExchangeApiService.mainnetUrl() }
    )
    
    // Obtém todas as criptomoedas do banco de dados
    val allCryptos: LiveData<List<CryptoEntity>> = cryptoDao.getAllCryptos()
    
    // Obtém todas as criptomoedas como lista (para uso síncrono)
    suspend fun getAllCryptosList(): List<CryptoEntity> {
        return withContext(Dispatchers.IO) {
            cryptoDao.getAllCryptosList()
        }
    }
    
    // Cache para evitar atualizações muito frequentes
    private var lastRefreshTime = 0L
    private val refreshInterval = 10 * 1000L // 10 segundos para tempo real
    
    // Atualiza os dados das criptomoedas a partir da API (otimizado)
    suspend fun refreshCryptos() {
        val currentTime = System.currentTimeMillis()
        
        // Evita atualizações muito frequentes
        if (currentTime - lastRefreshTime < refreshInterval) {
            android.util.Log.d("CryptoRepository", "Refresh muito recente, usando cache")
            return
        }
        
        lastRefreshTime = currentTime
        performRefresh()
    }
    
    // Força atualização imediata sem verificar cache
    suspend fun forceRefreshCryptos() {
        android.util.Log.d("CryptoRepository", "FORÇANDO atualização imediata")
        lastRefreshTime = System.currentTimeMillis()
        performRefresh()
    }
    
    private suspend fun performRefresh() {
        
        withContext(Dispatchers.IO) {
            try {
                android.util.Log.d("CryptoRepository", "Atualizando criptomoedas da API...")
                
                // OTIMIZAÇÃO: Buscar top 100 para ter lista completa
                val cryptoList = apiService.getTopCryptos(perPage = 100)
                
                // Converte para entidades e salva no banco de dados
                // FILTRO: Apenas moedas que existem na Binance
                val entities = cryptoList.mapNotNull { it.toCryptoEntity() }.mapNotNull { entity ->
                    // SEMPRE buscar preço real da Binance para garantir precisão
                    val symbolUsdt = entity.symbol.replace("-", "") + "USDT"
                    try {
                        android.util.Log.d("CryptoRepository", "🔍 Verificando ${entity.symbol} na Binance...")
                        val tickerResponse = exchangeApi.getTickerPrice(symbolUsdt)
                        val priceString = tickerResponse.price
                        val price = priceString.toDouble()
                        
                        if (price > 0) {
                            android.util.Log.d("CryptoRepository", "✅ ${entity.symbol} EXISTE na Binance - Preço: $price USD")
                            // Retorna a entidade com preço da Binance
                            entity.copy(currentPrice = price)
                        } else {
                            android.util.Log.d("CryptoRepository", "❌ ${entity.symbol} preço inválido na Binance - REMOVIDO da lista")
                            null  // Remove da lista
                        }
                    } catch (e: Exception) { 
                        android.util.Log.d("CryptoRepository", "❌ ${entity.symbol} NÃO EXISTE na Binance - REMOVIDO da lista")
                        null  // Remove da lista se não existe na Binance
                    }
                }
                
                // Usar REPLACE para atualizar existentes e manter antigas se API falhar parcialmente
                cryptoDao.insertAll(entities)
                android.util.Log.d("CryptoRepository", "Criptomoedas atualizadas: ${entities.size}")
            } catch (e: Exception) {
                android.util.Log.e("CryptoRepository", "Erro ao atualizar criptomoedas", e)
                e.printStackTrace()
            }
        }
    }
    
    // Busca uma criptomoeda específica pelo símbolo
    suspend fun getCryptoBySymbol(symbol: String): CryptoEntity? {
        return withContext(Dispatchers.IO) {
            cryptoDao.getCryptoBySymbol(symbol)
        }
    }
    
    // Obtém as criptomoedas com maior valorização
    suspend fun getTopGainers(limit: Int = 10): List<CryptoEntity> {
        return withContext(Dispatchers.IO) {
            cryptoDao.getTopGainers(limit)
        }
    }
    
    // Obtém as criptomoedas com maior desvalorização
    suspend fun getTopLosers(limit: Int = 10): List<CryptoEntity> {
        return withContext(Dispatchers.IO) {
            cryptoDao.getTopLosers(limit)
        }
    }
}