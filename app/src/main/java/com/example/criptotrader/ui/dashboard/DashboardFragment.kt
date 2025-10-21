package com.example.criptotrader.ui.dashboard

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL
import androidx.navigation.fragment.findNavController
import com.example.criptotrader.databinding.FragmentDashboardBinding
import com.example.criptotrader.ui.adapters.CryptoListAdapter
import com.example.criptotrader.ui.adapters.TopGainersAdapter
import android.content.Intent

class DashboardFragment : Fragment() {

    private var _binding: FragmentDashboardBinding? = null
    private val binding get() = _binding!!
    
    private lateinit var dashboardViewModel: DashboardViewModel
    private lateinit var cryptoAdapter: CryptoListAdapter
    private lateinit var topGainersAdapter: TopGainersAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        // CORREÇÃO: Usar requireActivity() para compartilhar a mesma instância com SettingsFragment
        dashboardViewModel = ViewModelProvider(requireActivity()).get(DashboardViewModel::class.java)

        _binding = FragmentDashboardBinding.inflate(inflater, container, false)
        val root: View = binding.root

        setupRecyclerView()
        observeViewModel()
        setupRefreshOnTouch()
        // Removido setupSwipeRefresh para simplificar a compilação inicial

        // Botão para abrir gráfico básico (símbolo padrão)
        binding.buttonOpenChart.setOnClickListener {
            try {
                val intent = Intent(requireContext(), com.example.criptotrader.ui.chart.ChartActivity::class.java)
                intent.putExtra("symbol", "BTCUSDT")
                intent.putExtra("interval", "5m")
                startActivity(intent)
            } catch (e: Exception) {
                android.util.Log.e("DashboardFragment", "Erro ao abrir ChartActivity", e)
                android.widget.Toast.makeText(requireContext(), "Falha ao abrir gráfico: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        // Botão para abrir histórico de momentum
        binding.buttonOpenMomentumHistory.setOnClickListener {
            try {
                val intent = Intent(requireContext(), com.example.criptotrader.ui.momentum.MomentumHistoryActivity::class.java)
                startActivity(intent)
            } catch (e: Exception) {
                android.util.Log.e("DashboardFragment", "Erro ao abrir MomentumHistoryActivity", e)
                android.widget.Toast.makeText(requireContext(), "Falha ao abrir histórico: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
            }
        }

        // Alerta de conectividade ao abrir a tela
        context?.let { ctx ->
            if (!com.example.criptotrader.util.NetworkUtils.isOnline(ctx)) {
                androidx.appcompat.app.AlertDialog.Builder(requireContext())
                    .setTitle("Sem Internet")
                    .setMessage("Sem conexão com a internet")
                    .setIcon(android.R.drawable.ic_dialog_alert)
                    .setPositiveButton("OK", null)
                    .show()
            }
        }

        return root
    }

    private fun setupRecyclerView() {
        // Configurar RecyclerView das criptos principais
        cryptoAdapter = CryptoListAdapter()
        binding.recyclerViewTopCryptos.apply {
            layoutManager = LinearLayoutManager(context)
            adapter = cryptoAdapter
        }
        
        // Configurar RecyclerView horizontal dos maiores ganhadores
        topGainersAdapter = TopGainersAdapter { crypto ->
            // Navegar para trading com a cripto selecionada
            try {
                val bottomNav = requireActivity().findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(com.example.criptotrader.R.id.nav_view)
                bottomNav.selectedItemId = com.example.criptotrader.R.id.navigation_trading
                com.example.criptotrader.ui.navigation.NavigationBus.selectedSymbol.postValue(crypto.symbol.uppercase())
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, "Abra a aba Trading para operar ${crypto.symbol}", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        binding.recyclerTopGainers.apply {
            layoutManager = LinearLayoutManager(context, HORIZONTAL, false)
            adapter = topGainersAdapter
        }
    }

    private fun observeViewModel() {
        // Observa as criptomoedas principais
        dashboardViewModel.topCryptos.observe(viewLifecycleOwner) { cryptos ->
            cryptoAdapter.submitList(cryptos)
            // CORREÇÃO: Não esconder progressBar aqui, deixar para o observer de isLoading
            android.util.Log.d("DashboardFragment", "Criptomoedas carregadas: ${cryptos.size}")
        }
        
        // Observa os maiores ganhadores
        dashboardViewModel.topGainers.observe(viewLifecycleOwner) { topGainers ->
            topGainersAdapter.updateTopGainers(topGainers)
        }

        // Observa o saldo total
        dashboardViewModel.totalBalance.observe(viewLifecycleOwner) { balance ->
            binding.textTotalBalance.text = com.example.criptotrader.util.CurrencyFormatter.formatAmount(requireContext(), balance)
        }

        // Observa o lucro/prejuízo total
        dashboardViewModel.totalProfitLoss.observe(viewLifecycleOwner) { profitLoss ->
            binding.textProfitLoss.text = com.example.criptotrader.util.CurrencyFormatter.formatAmount(requireContext(), profitLoss)
            // Define a cor com base no valor (verde para lucro, vermelho para prejuízo)
            if (profitLoss >= 0) {
                binding.textProfitLoss.setTextColor(resources.getColor(android.R.color.holo_green_dark, null))
            } else {
                binding.textProfitLoss.setTextColor(resources.getColor(android.R.color.holo_red_dark, null))
            }
        }

        // Observa o estado de carregamento
        dashboardViewModel.isLoading.observe(viewLifecycleOwner) { isLoading ->
            android.util.Log.d("DashboardFragment", "isLoading: $isLoading")
            binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
            
            // CORREÇÃO: Mostrar/ocultar lista baseado no loading
            if (isLoading) {
                binding.recyclerViewTopCryptos.visibility = View.GONE
            } else {
                binding.recyclerViewTopCryptos.visibility = View.VISIBLE
            }
        }

        // Observa erros
        dashboardViewModel.error.observe(viewLifecycleOwner) { errorMessage ->
            if (errorMessage.isNotEmpty()) {
                binding.textError.visibility = View.VISIBLE
                binding.textError.text = errorMessage
            } else {
                binding.textError.visibility = View.GONE
            }
            // Removido binding.swipeRefresh.isRefreshing = false para simplificar a compilação inicial
        }
    }

    // CORREÇÃO: Adicionar refresh ao tocar na tela
    private fun setupRefreshOnTouch() {
        binding.root.setOnClickListener {
            android.util.Log.d("DashboardFragment", "Tela tocada - refresh imediato")
            dashboardViewModel.immediateRefresh()
        }
    }

    // Removido método setupSwipeRefresh para simplificar a compilação inicial

    override fun onResume() {
        super.onResume()
        android.util.Log.d("DashboardFragment", "onResume - Iniciando carregamento")
        
        // CORREÇÃO: Verificar se já temos dados antes de recarregar
        val currentCryptos = dashboardViewModel.topCryptos.value
        android.util.Log.d("DashboardFragment", "Criptomoedas atuais: ${currentCryptos?.size ?: 0}")
        
        // CORREÇÃO: Se não tem dados, forçar refresh imediato
        if (currentCryptos.isNullOrEmpty()) {
            android.util.Log.d("DashboardFragment", "Sem dados, refresh imediato")
            dashboardViewModel.immediateRefresh()
        } else {
            android.util.Log.d("DashboardFragment", "Tem dados, refresh normal")
            dashboardViewModel.refreshData()
        }
        // Força atualização do saldo da carteira
        dashboardViewModel.refreshWalletBalance()
        
        android.util.Log.d("DashboardFragment", "onResume - Carregamento iniciado")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}