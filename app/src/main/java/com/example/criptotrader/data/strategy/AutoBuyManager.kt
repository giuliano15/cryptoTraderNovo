package com.example.criptotrader.data.strategy

import android.util.Log
import com.example.criptotrader.data.database.AppDatabase
import com.example.criptotrader.data.database.dao.AutoBuyOrderDao
import com.example.criptotrader.data.database.entity.AutoBuyAmountType
import com.example.criptotrader.data.database.entity.AutoBuyEntryType
import com.example.criptotrader.data.database.entity.AutoBuyExecutionReason
import com.example.criptotrader.data.database.entity.AutoBuyOrderEntity
import com.example.criptotrader.data.database.entity.AutoSellTargetType
import com.example.criptotrader.data.network.ExchangeApiService
import com.example.criptotrader.data.preferences.SettingsPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Gerenciador de compras automáticas (AutoBuy)
 */
class AutoBuyManager(private val application: android.app.Application) {
    private val db = AppDatabase.getDatabase(application)
    private val dao: AutoBuyOrderDao = db.autoBuyOrderDao()
    private val settings = SettingsPreferences(application)
    private val exchangeApi by lazy { ExchangeApiService.Factory(settings).create() }
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    val activeOrders: Flow<List<AutoBuyOrderEntity>> = dao.getActiveOrders()

    fun startPeriodicMonitor(
        intervalMs: Long = 1500L,
        getAskBrl: suspend (String) -> Double
    ) {
        Log.i("AutoBuyManager", "🚀 Iniciando monitoramento periódico de compras (intervalo: ${intervalMs}ms)")
        scope.launch {
            while (isActive) {
                try {
                    val snapshot = try { activeOrders.first() } catch (_: Exception) { emptyList() }
                    val active = snapshot.filter { it.isActive && it.executedAt == null }
                    Log.d("AutoBuyManager", "🔍 Ordens ativas encontradas: ${active.size}")
                    if (active.isEmpty()) {
                        delay(intervalMs)
                        continue
                    }
                    active.forEach { order ->
                        try {
                            Log.d("AutoBuyManager", "[${order.symbol}] 🔍 Processando ordem de compra:")
                            Log.d("AutoBuyManager", "  - Order ID: ${order.orderId}")
                            Log.d("AutoBuyManager", "  - Tipo de entrada: ${order.entryType}")
                            Log.d("AutoBuyManager", "  - Valor de entrada: R$ ${String.format("%.6f", order.entryValue)}")
                            Log.d("AutoBuyManager", "  - Ativa: ${order.isActive}")
                            Log.d("AutoBuyManager", "  - Executada em: ${order.executedAt}")
                            
                            val currentPriceBrl = getAskBrl(order.symbol)
                            Log.d("AutoBuyManager", "[${order.symbol}] 📡 Preço atual obtido: R$ ${String.format("%.6f", currentPriceBrl)}")
                            if (currentPriceBrl <= 0.0) {
                                Log.w("AutoBuyManager", "[${order.symbol}] ⚠️ Preço inválido, pulando ordem")
                                return@forEach
                            }

                            val shouldEnter = when (order.entryType) {
                                AutoBuyEntryType.PRICE_TARGET_BRL.name -> {
                                    // CORREÇÃO: Comprar quando preço atual <= alvo (com tolerância de 0,1%)
                                    val tolerance = order.entryValue * 0.001
                                    val shouldExecute = currentPriceBrl <= (order.entryValue + tolerance)
                                    Log.d("AutoBuyManager", "[${order.symbol}] Preço atual: R$ ${String.format("%.6f", currentPriceBrl)} | Alvo: R$ ${String.format("%.6f", order.entryValue)} | Tolerância: R$ ${String.format("%.6f", tolerance)} | Executar: $shouldExecute")
                                    shouldExecute
                                }
                                AutoBuyEntryType.PERCENTAGE_DROP.name -> {
                                    val ref = order.referencePriceBrl ?: return@forEach
                                    if (ref <= 0) return@forEach
                                    val dropPct = (ref - currentPriceBrl) / ref * 100.0
                                    val shouldExecute = dropPct >= order.entryValue
                                    Log.d("AutoBuyManager", "[${order.symbol}] Queda: ${String.format("%.2f", dropPct)}% | Alvo: ${String.format("%.2f", order.entryValue)}% | Executar: $shouldExecute")
                                    shouldExecute
                                }
                                else -> false
                            }

                            if (shouldEnter) {
                                Log.i("AutoBuyManager", "🚀 Executando COMPRA ${order.symbol} - preço atual atingiu o alvo!")
                                executeBuyOrder(order, currentPriceBrl)
                            }
                        } catch (e: Exception) {
                            Log.e("AutoBuyManager", "Erro ao avaliar ordem de compra: ${e.message}")
                        }
                    }
                } catch (_: Exception) {
                }
                delay(intervalMs)
            }
        }
    }

    private suspend fun executeBuyOrder(order: AutoBuyOrderEntity, buyPriceBrl: Double) {
        Log.i("AutoBuyManager", "🚀 Executando BUY ${order.orderId} ${order.symbol} @BRL ${String.format("%.6f", buyPriceBrl)}")
        val pair = if (order.symbol.uppercase().endsWith("USDT")) order.symbol.uppercase() else (order.symbol.uppercase() + "USDT")

        val simulated = kotlinx.coroutines.runBlocking { settings.isSimulatedMode() }
        val apiKey = kotlinx.coroutines.runBlocking { settings.getApiKey() }
        val apiSecret = kotlinx.coroutines.runBlocking { settings.getApiSecret() }

        // Calcular quantidade a comprar
        val quantity = when (order.amountType) {
            AutoBuyAmountType.BRL_VALUE.name -> {
                if (buyPriceBrl > 0) order.amountValue / buyPriceBrl else 0.0
            }
            AutoBuyAmountType.CRYPTO_AMOUNT.name -> order.amountValue
            else -> 0.0
        }
        if (quantity <= 0) {
            Log.e("AutoBuyManager", "Quantidade inválida calculada (<=0), abortando BUY")
            return
        }

        // Ajustar quantidade conforme filtros da exchange
        val adjQtyStr = try {
            val info = exchangeApi.getExchangeInfo(pair)
            val s = info.symbols.firstOrNull { it.symbol.equals(pair, true) }
            val lot = s?.filters?.firstOrNull { it.filterType == "LOT_SIZE" }
            val step = lot?.stepSize?.toBigDecimalOrNull()
            val minQty = lot?.minQty?.toBigDecimalOrNull()
            val original = java.math.BigDecimal(quantity.toString())
            val adjusted = if (step != null && step > java.math.BigDecimal.ZERO) floorToStep(original, step) else original
            if (minQty != null && adjusted < minQty) {
                Log.e("AutoBuyManager", "Quantidade $adjusted < minQty $minQty — não enviando ordem")
                return
            }
            formatQuantityForBinance(adjusted)
        } catch (e: Exception) {
            Log.e("AutoBuyManager", "Falha ao ajustar quantidade: ${e.message}")
            return
        }

        // CORREÇÃO: Usar TradeRepository (mesma lógica que funciona)
        var executed = false
        try {
            val tradeRepository = com.example.criptotrader.data.repository.TradeRepository(
                tradeDao = com.example.criptotrader.data.database.AppDatabase.getDatabase(application).tradeDao(),
                settings = settings,
                exchangeApiFactory = { com.example.criptotrader.data.network.ExchangeApiService.Factory(it).create() }
            )
            
            val tradeId = tradeRepository.createBuyOrder(
                symbol = order.symbol,
                price = buyPriceBrl,
                amount = quantity,
                exchange = "Binance"
            )
            
            Log.i("AutoBuyManager", "✅ BUY executado via TradeRepository - Trade ID: $tradeId")
            executed = true
        } catch (e: Exception) {
            Log.e("AutoBuyManager", "❌ Erro ao executar BUY via TradeRepository: ${e.message}", e)
        }

        if (executed) {
            // CORREÇÃO: Manter isActive = true se há alvo de venda pendente
            val hasSellTarget = order.sellTargetType != null && order.sellTargetValue != null
            val updated = order.copy(
                isActive = hasSellTarget, // Manter ativa se há venda pendente
                executedAt = System.currentTimeMillis(),
                executedPrice = null, // Não definir preço de venda ainda
                executionReason = AutoBuyExecutionReason.TARGET_REACHED.name
            )
            dao.updateOrder(updated)
            
            if (hasSellTarget) {
                Log.i("AutoBuyManager", "✅ BUY executado - operação mantida ATIVA para venda")
                Log.i("AutoBuyManager", "🔄 Status: AGUARDANDO VENDA (lucro alvo: R$ ${String.format("%.2f", order.sellTargetValue)})")
            } else {
                Log.i("AutoBuyManager", "✅ BUY executado - operação FINALIZADA (sem alvo de venda)")
            }

            // Encadear AutoSell se configurado
            try {
                if (order.sellTargetType != null && order.sellTargetValue != null) {
                    val autoSell = AutoSellManager(application)
                    val targetType = when (order.sellTargetType) {
                        AutoSellTargetType.FIXED_AMOUNT.name -> AutoSellTargetType.FIXED_AMOUNT
                        AutoSellTargetType.PERCENTAGE.name -> AutoSellTargetType.PERCENTAGE
                        AutoSellTargetType.PRICE_TARGET.name -> AutoSellTargetType.PRICE_TARGET
                        else -> AutoSellTargetType.FIXED_AMOUNT
                    }
                    autoSell.addOrder(
                        symbol = order.symbol,
                        buyPrice = buyPriceBrl,
                        quantity = quantity,
                        buyValue = buyPriceBrl * quantity,
                        targetType = targetType,
                        targetValue = order.sellTargetValue,
                        stopLossType = order.sellStopLossType?.let {
                            when (it) {
                                AutoSellTargetType.FIXED_AMOUNT.name -> AutoSellTargetType.FIXED_AMOUNT
                                AutoSellTargetType.PERCENTAGE.name -> AutoSellTargetType.PERCENTAGE
                                AutoSellTargetType.PRICE_TARGET.name -> AutoSellTargetType.PRICE_TARGET
                                else -> null
                            }
                        },
                        stopLossValue = order.sellStopLossValue,
                        timeLimitMinutes = order.timeLimitMinutes,
                        feeBuyPercent = order.feeBuyPercent, // CORREÇÃO: Usar taxas da ordem ou buscar da Binance
                        feeSellPercent = order.feeSellPercent // CORREÇÃO: Usar taxas da ordem ou buscar da Binance
                    )
                    Log.i("AutoBuyManager", "🔗 Ordem de AutoSell criada após BUY")
                }
            } catch (e: Exception) {
                Log.e("AutoBuyManager", "Falha ao criar AutoSell após BUY: ${e.message}")
            }
        }
    }

    fun shutdown() { scope.cancel() }

    private fun formatQuantityForBinance(quantity: java.math.BigDecimal): String {
        val text = quantity.stripTrailingZeros().toPlainString()
        return if (text.contains('.')) text.trimEnd('0').trimEnd('.') else text
    }

    private fun floorToStep(value: java.math.BigDecimal, step: java.math.BigDecimal): java.math.BigDecimal {
        if (step.compareTo(java.math.BigDecimal.ZERO) == 0) return value
        val scale = step.stripTrailingZeros().scale().coerceAtLeast(0)
        val divided = value.divide(step, 0, java.math.RoundingMode.DOWN)
        return divided.multiply(step).setScale(scale, java.math.RoundingMode.DOWN)
    }
}


