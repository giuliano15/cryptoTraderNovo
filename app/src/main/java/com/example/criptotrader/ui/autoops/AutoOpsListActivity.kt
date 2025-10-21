package com.example.criptotrader.ui.autoops

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.criptotrader.R
import com.example.criptotrader.data.database.entity.AutoBuyOrderEntity
import com.example.criptotrader.ui.autobuy.AutoBuyViewModel
import com.example.criptotrader.util.FullscreenHelper
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.launch

/**
 * Tela para listar e gerenciar operações automáticas criadas.
 */
class AutoOpsListActivity : AppCompatActivity() {

    private lateinit var viewModel: AutoBuyViewModel
    private lateinit var adapter: AutoOpsAdapter
    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyStateLayout: View
    private lateinit var fabNewOperation: FloatingActionButton
    
    // Resumo
    private lateinit var textTotalActive: TextView
    private lateinit var textTotalExecuted: TextView
    private lateinit var textTotalProfit: TextView
    
    // Filtros
    private lateinit var spinnerStatusFilter: Spinner
    private lateinit var spinnerSymbolFilter: Spinner
    
    // Receiver para atualizar UI quando venda automática for executada
    private val autoSellReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: android.content.Intent?) {
            if (intent?.action == "com.example.criptotrader.AUTO_SELL_EXECUTED") {
                val orderId = intent.getStringExtra("order_id")
                val symbol = intent.getStringExtra("symbol")
                val profit = intent.getDoubleExtra("profit", 0.0)
                
                android.util.Log.d("AutoOpsListActivity", "📡 Broadcast recebido: venda executada")
                android.util.Log.d("AutoOpsListActivity", "  - OrderId: $orderId")
                android.util.Log.d("AutoOpsListActivity", "  - Symbol: $symbol")
                android.util.Log.d("AutoOpsListActivity", "  - Profit: R$ ${String.format("%.2f", profit)}")
                
                // Forçar atualização da UI
                lifecycleScope.launch {
                    viewModel.getAllAutoBuyOrders().collect { orders ->
                        updateUI(orders)
                        updateSummary(orders)
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Ativa o modo fullscreen imersivo
        FullscreenHelper.enableFullscreen(this)
        
        setContentView(R.layout.activity_auto_ops_list)
        
        setupToolbar()
        setupViews()
        setupViewModel()
        setupRecyclerView()
        setupFilters()
        setupFab()
        observeData()
        registerAutoSellReceiver()
    }
    
    private fun registerAutoSellReceiver() {
        val filter = android.content.IntentFilter("com.example.criptotrader.AUTO_SELL_EXECUTED")
        registerReceiver(autoSellReceiver, filter)
        android.util.Log.d("AutoOpsListActivity", "📡 Receiver registrado para vendas automáticas")
    }
    
    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(autoSellReceiver)
            android.util.Log.d("AutoOpsListActivity", "📡 Receiver desregistrado")
        } catch (e: Exception) {
            android.util.Log.e("AutoOpsListActivity", "Erro ao desregistrar receiver: ${e.message}")
        }
    }

    private fun setupToolbar() {
        val toolbar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Operações Automáticas"
        toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
    }

    private fun setupViews() {
        recyclerView = findViewById(R.id.recycler_auto_ops)
        emptyStateLayout = findViewById(R.id.layout_empty_state)
        fabNewOperation = findViewById(R.id.fab_new_operation)
        
        textTotalActive = findViewById(R.id.text_total_active)
        textTotalExecuted = findViewById(R.id.text_total_executed)
        textTotalProfit = findViewById(R.id.text_total_profit)
        
        spinnerStatusFilter = findViewById(R.id.spinner_status_filter)
        spinnerSymbolFilter = findViewById(R.id.spinner_symbol_filter)
    }

    private fun setupViewModel() {
        viewModel = ViewModelProvider(this, ViewModelProvider.AndroidViewModelFactory.getInstance(application))[AutoBuyViewModel::class.java]
    }

    private fun setupRecyclerView() {
        adapter = AutoOpsAdapter(
            onPauseClick = { operation -> pauseOperation(operation) },
            onEditClick = { operation -> editOperation(operation) },
            onDeleteClick = { operation -> deleteOperation(operation) }
        )
        
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter
        try {
            val divider = androidx.recyclerview.widget.DividerItemDecoration(this, LinearLayoutManager.VERTICAL)
            val drawable = androidx.core.content.ContextCompat.getDrawable(this, com.example.criptotrader.R.drawable.divider_white)
            if (drawable != null) divider.setDrawable(drawable)
            recyclerView.addItemDecoration(divider)
        } catch (_: Exception) {}
    }

    private fun setupFilters() {
        // Filtro de status
        val statusOptions = listOf("Todas", "Ativas", "Pausadas", "Executadas")
        val statusAdapter = ArrayAdapter(this, R.layout.spinner_item, statusOptions)
        statusAdapter.setDropDownViewResource(R.layout.spinner_dropdown_item)
        spinnerStatusFilter.adapter = statusAdapter
        
        // Filtro de símbolo será preenchido dinamicamente
        val symbolAdapter = ArrayAdapter<String>(this, R.layout.spinner_item, mutableListOf())
        symbolAdapter.setDropDownViewResource(R.layout.spinner_dropdown_item)
        spinnerSymbolFilter.adapter = symbolAdapter
        
        // Listeners dos filtros
        spinnerStatusFilter.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                applyFilters()
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }
        
        spinnerSymbolFilter.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                applyFilters()
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }
    }

    private fun setupFab() {
        fabNewOperation.setOnClickListener {
            val intent = Intent(this, AutoOpsActivity::class.java)
            startActivity(intent)
        }
        
        findViewById<android.widget.Button>(R.id.button_create_first).setOnClickListener {
            val intent = Intent(this, AutoOpsActivity::class.java)
            startActivity(intent)
        }
    }

    private fun observeData() {
        lifecycleScope.launch {
            viewModel.getAllAutoBuyOrders().collect { orders ->
                updateUI(orders)
                updateSummary(orders)
                updateSymbolFilter(orders)
            }
        }
    }

    private fun updateUI(orders: List<AutoBuyOrderEntity>) {
        val filteredOrders = applyFilters(orders)
        adapter.submitList(filteredOrders)
        
        if (filteredOrders.isEmpty()) {
            recyclerView.visibility = View.GONE
            emptyStateLayout.visibility = View.VISIBLE
        } else {
            recyclerView.visibility = View.VISIBLE
            emptyStateLayout.visibility = View.GONE
        }
    }

            private fun updateSummary(orders: List<AutoBuyOrderEntity>) {
                // Aguardando compra
                val waitingBuyCount = orders.count { it.isActive && it.executedAt == null }
                
                // Aguardando venda (compra executada)
                val waitingSellCount = orders.count { it.executedAt != null && it.executedPrice == null }
                
                // Total ativas = aguardando compra + aguardando venda
                val totalActiveCount = waitingBuyCount + waitingSellCount
                
                // Completamente finalizadas
                val completedCount = orders.count { it.executedAt != null && it.executedPrice != null }
                
                // Lucro total apenas das operações finalizadas
                val totalProfit = orders.sumOf {
                    if (it.executedAt != null && it.executedPrice != null) {
                        val quantity = if (it.amountType == "BRL_VALUE") it.amountValue / it.entryValue else it.amountValue
                        quantity * (it.executedPrice - it.entryValue)
                    } else 0.0
                }

                textTotalActive.text = totalActiveCount.toString()
                textTotalExecuted.text = completedCount.toString()
                textTotalProfit.text = "R$ ${String.format("%.2f", totalProfit)}"
            }

    private fun updateSymbolFilter(orders: List<AutoBuyOrderEntity>) {
        val symbols = orders.map { it.symbol }.distinct().sorted()
        val allSymbols = listOf("Todos") + symbols
        
        val adapter = spinnerSymbolFilter.adapter as ArrayAdapter<String>
        adapter.clear()
        adapter.addAll(allSymbols)
        adapter.notifyDataSetChanged()
    }

    private fun applyFilters(): List<AutoBuyOrderEntity> {
        lifecycleScope.launch {
            viewModel.getAllAutoBuyOrders().collect { orders ->
                val filtered = applyFilters(orders)
                updateUI(filtered)
            }
        }
        return emptyList()
    }

            private fun applyFilters(orders: List<AutoBuyOrderEntity>): List<AutoBuyOrderEntity> {
                var filtered = orders

                // Filtro por status melhorado
                val statusFilter = spinnerStatusFilter.selectedItem as? String
                filtered = when (statusFilter) {
                    "Ativas" -> filtered.filter { 
                        // Aguardando compra OU aguardando venda (mas NÃO finalizada)
                        (it.isActive && it.executedAt == null) || 
                        (it.executedAt != null && it.executedPrice == null && it.isActive)
                    }
                    "Pausadas" -> filtered.filter { !it.isActive && it.executedAt == null }
                    "Executadas" -> filtered.filter { 
                        // Apenas operações completamente finalizadas
                        it.executedAt != null && it.executedPrice != null 
                    }
                    else -> filtered
                }
        
        // Filtro por símbolo
        val symbolFilter = spinnerSymbolFilter.selectedItem as? String
        if (symbolFilter != null && symbolFilter != "Todos") {
            filtered = filtered.filter { it.symbol == symbolFilter }
        }
        
        return filtered
    }

    private fun pauseOperation(operation: AutoBuyOrderEntity) {
        lifecycleScope.launch {
            viewModel.pauseAutoBuyOrder(operation.orderId)
            android.widget.Toast.makeText(this@AutoOpsListActivity, "Operação pausada", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun editOperation(operation: AutoBuyOrderEntity) {
        val intent = Intent(this, AutoOpsActivity::class.java).apply {
            putExtra("edit_operation_id", operation.orderId)
            putExtra("symbol", operation.symbol)
        }
        startActivity(intent)
    }

    private fun deleteOperation(operation: AutoBuyOrderEntity) {
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Excluir Operação")
            .setMessage("Tem certeza que deseja excluir esta operação automática?")
            .setPositiveButton("Excluir") { _, _ ->
                lifecycleScope.launch {
                    viewModel.deleteAutoBuyOrder(operation.orderId)
                    android.widget.Toast.makeText(this@AutoOpsListActivity, "Operação excluída", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        // Recarregar dados quando voltar para a tela
        observeData()
        checkSystemStatus() // Verificar status do sistema
    }
    
    private fun checkSystemStatus() {
        lifecycleScope.launch {
            try {
                val settings = com.example.criptotrader.data.preferences.SettingsPreferences(this@AutoOpsListActivity)
                
                val realtimeEnabled = settings.isRealtimeMonitorEnabled()
                val autoTradingEnabled = settings.getAutoTradingEnabled()
                val simulatedMode = settings.isSimulatedMode()
                
                android.util.Log.d("AutoOpsListActivity", "🔍 Status do Sistema:")
                android.util.Log.d("AutoOpsListActivity", "  - Monitor em Tempo Real: $realtimeEnabled")
                android.util.Log.d("AutoOpsListActivity", "  - Trading Automático: $autoTradingEnabled")
                android.util.Log.d("AutoOpsListActivity", "  - Modo Simulado: $simulatedMode")
                
                // CORREÇÃO: Remover toasts desnecessários - apenas log para debug
                // O trading automático agora é habilitado por padrão
                
            } catch (e: Exception) {
                android.util.Log.e("AutoOpsListActivity", "Erro ao verificar status: ${e.message}")
            }
        }
    }
}
