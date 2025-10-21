package com.example.criptotrader.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.work.*
import com.example.criptotrader.data.network.ExchangeApiService
import com.example.criptotrader.data.preferences.SettingsPreferences
import com.example.criptotrader.databinding.FragmentSettingsBinding
import com.example.criptotrader.worker.TradingWorker
import com.example.criptotrader.ui.dashboard.DashboardViewModel
import com.example.criptotrader.data.ml.MLTrainingManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    
    private lateinit var settingsViewModel: SettingsViewModel
    private var dashboardViewModel: DashboardViewModel? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        settingsViewModel = ViewModelProvider(this).get(SettingsViewModel::class.java)
        
        // Tenta obter o DashboardViewModel se estiver disponível
        try {
            dashboardViewModel = ViewModelProvider(requireActivity()).get(DashboardViewModel::class.java)
        } catch (e: Exception) {
            // DashboardViewModel pode não estar disponível em todos os contextos
            android.util.Log.d("SettingsFragment", "DashboardViewModel não disponível")
        }

        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        val root: View = binding.root

        setupButtons()
        setupEnvSwitches()
        setupThemeControls()
        observeViewModel()

        return root
    }

    private fun setupSwitches() { /* Trading switches removidos desta tela */ }

    private fun setupEnvSwitches() {
        try {
            // Sync inicial
            settingsViewModel.simulatedMode.observe(viewLifecycleOwner) { isEnabled ->
                binding.root.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(
                    com.example.criptotrader.R.id.switch_simulated_mode
                )?.isChecked = isEnabled
                updateEnvStatusText()
            }
            settingsViewModel.useTestnet.observe(viewLifecycleOwner) { isEnabled ->
                binding.root.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(
                    com.example.criptotrader.R.id.switch_use_testnet
                )?.isChecked = isEnabled
                updateEnvStatusText()
            }

            // Listeners
            binding.root.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(
                com.example.criptotrader.R.id.switch_simulated_mode
            )?.setOnCheckedChangeListener { _, isChecked ->
                lifecycleScope.launch {
                    settingsViewModel.setSimulatedMode(isChecked)
                    showEnvToggleSnackbar(isChecked, isSimulated = true)
                    updateEnvStatusText()
                    // Aguarda salvamento terminar antes de notificar Dashboard
                    kotlinx.coroutines.delay(200)
                    // Notifica o Dashboard para atualizar o saldo
                    dashboardViewModel?.onModeChanged()
                }
            }
            binding.root.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(
                com.example.criptotrader.R.id.switch_use_testnet
            )?.setOnCheckedChangeListener { _, isChecked ->
                lifecycleScope.launch {
                    settingsViewModel.setUseTestnet(isChecked)
                    showEnvToggleSnackbar(isChecked, isSimulated = false)
                    updateEnvStatusText()
                    // Aguarda salvamento terminar antes de notificar Dashboard
                    kotlinx.coroutines.delay(200)
                    // Notifica o Dashboard para atualizar o saldo
                    dashboardViewModel?.onModeChanged()
                }
            }
        } catch (_: Exception) { }
    }

    private fun setupThemeControls() {
        try {
            val radioLight = binding.root.findViewById<com.google.android.material.radiobutton.MaterialRadioButton>(com.example.criptotrader.R.id.radio_theme_light)
            val radioDark = binding.root.findViewById<com.google.android.material.radiobutton.MaterialRadioButton>(com.example.criptotrader.R.id.radio_theme_dark)

            // Sincronizar seleção inicial
            settingsViewModel.themeMode.observe(viewLifecycleOwner) { mode ->
                when (mode) {
                    "light" -> radioLight?.isChecked = true
                    "dark" -> radioDark?.isChecked = true
                    else -> radioLight?.isChecked = true // Padrão: tema claro
                }
            }

            val onChecked: (String) -> Unit = { mode -> settingsViewModel.setThemeMode(mode) }

            radioLight?.setOnCheckedChangeListener { _, isChecked -> if (isChecked) onChecked("light") }
            radioDark?.setOnCheckedChangeListener { _, isChecked -> if (isChecked) onChecked("dark") }
        } catch (_: Exception) { }
    }

    private fun updateEnvStatusText() {
        try {
            val useTestnet = settingsViewModel.useTestnet.value == true
            val simulated = settingsViewModel.simulatedMode.value == true
            val statusView = binding.root.findViewById<android.widget.TextView>(
                com.example.criptotrader.R.id.text_env_status
            )
            val (text, colorRes) = when {
                simulated -> "Status: Simulado — ordens reais desativadas" to android.R.color.holo_red_dark
                useTestnet -> "Status: Testnet — sem dinheiro real" to android.R.color.holo_orange_dark
                else -> "Status: Real (Mainnet) — ordens reais habilitadas" to android.R.color.holo_green_dark
            }
            statusView?.text = text
            statusView?.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), colorRes))
        } catch (_: Exception) { }
    }

    private fun showEnvToggleSnackbar(isChecked: Boolean, isSimulated: Boolean) {
        try {
            val msg = when {
                isSimulated && isChecked -> "Modo simulado ativado (sem ordens reais)"
                isSimulated && !isChecked -> "Modo simulado desativado"
                !isSimulated && isChecked -> "Testnet ativada (sem dinheiro real)"
                else -> "Testnet desativada (Mainnet real)"
            }
            com.google.android.material.snackbar.Snackbar.make(
                binding.root, msg, com.google.android.material.snackbar.Snackbar.LENGTH_SHORT
            ).show()
        } catch (_: Exception) { }
    }


    private fun setupButtons() {
        binding.buttonSaveApiKeys.setOnClickListener {
            val apiKey = binding.editTextApiKey.text.toString()
            val apiSecret = binding.editTextApiSecret.text.toString()
            if (apiKey.isNotEmpty() && apiSecret.isNotEmpty()) {
                settingsViewModel.saveApiCredentials(apiKey, apiSecret)
            } else {
                Toast.makeText(context, "Preencha todos os campos", Toast.LENGTH_SHORT).show()
            }
        }

        binding.buttonTestApiKeys?.setOnClickListener {
            settingsViewModel.testApiCredentials()
        }

        binding.buttonClearData.setOnClickListener {
            val ctx = requireContext()
            val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(ctx)
                .setTitle("Confirmar limpeza")
                .setMessage("Isso apagará todas as configurações e dados locais. Deseja continuar?")
                .setPositiveButton("Limpar") { _, _ ->
                    settingsViewModel.clearAllData()
                }
                .setNegativeButton("Cancelar", null)
                .create()
            dialog.show()
        }

        binding.buttonOpenNotificationSettings?.setOnClickListener {
            openNotificationSettingsSafe()
        }
        
        // Botão de treinar ML
        binding.root.findViewById<com.google.android.material.button.MaterialButton>(
            com.example.criptotrader.R.id.button_train_ml
        )?.setOnClickListener {
            startMLTraining()
        }
        
        // Botão de resetar ML
        binding.root.findViewById<com.google.android.material.button.MaterialButton>(
            com.example.criptotrader.R.id.button_reset_ml
        )?.setOnClickListener {
            resetMLOnly()
        }
        
        // Carregar progresso ML ao abrir
        loadMLProgress()

        // Switch de monitoramento em tempo real
        try {
            // Inicializa estado do switch a partir do ViewModel
            settingsViewModel.realtimeMonitor.observe(viewLifecycleOwner) { enabled ->
                binding.switchRealtimeMonitor?.isChecked = enabled == true
            }
            binding.switchRealtimeMonitor?.setOnCheckedChangeListener { _, isChecked ->
                settingsViewModel.setRealtimeMonitorEnabled(isChecked)
            }
        } catch (_: Exception) { }
        
        // Switch de alertas de momentum
        try {
            val switchMomentum = binding.root.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(
                com.example.criptotrader.R.id.switch_momentum_alerts
            )
            
            // Sincronizar estado inicial
            settingsViewModel.momentumAlertsEnabled.observe(viewLifecycleOwner) { enabled ->
                switchMomentum?.isChecked = enabled == true
            }
            
            // Listener quando mudar
            switchMomentum?.setOnCheckedChangeListener { _, isChecked ->
                settingsViewModel.setMomentumAlertsEnabled(isChecked)
            }
        } catch (_: Exception) { }
        
        // Botão de teste de notificação de momentum
        binding.root.findViewById<android.view.View>(com.example.criptotrader.R.id.button_test_momentum_alert)?.setOnClickListener {
            try {
                val notificationHelper = com.example.criptotrader.util.NotificationHelper(requireContext())
                notificationHelper.showMomentumNotification(
                    "🧪 TESTE - DOGE Momentum!",
                    "Esta é uma notificação de TESTE.\n\n+4.2% em 15min | Volume 3x acima da média\nScore: 85/100\nPreço: R$ 0,42\n\n✅ Se você viu esta notificação, o sistema está funcionando!",
                    "DOGE"
                )
                Toast.makeText(context, "Notificação de teste enviada! Verifique a barra de notificações.", Toast.LENGTH_LONG).show()
                android.util.Log.d("SettingsFragment", "✅ Notificação de teste enviada")
            } catch (e: Exception) {
                Toast.makeText(context, "Erro ao enviar teste: ${e.message}", Toast.LENGTH_SHORT).show()
                android.util.Log.e("SettingsFragment", "Erro ao testar notificação: ${e.message}")
            }
        }

        // Botão para forçar scan de momentum (TESTE)
        binding.root.findViewById<android.view.View>(com.example.criptotrader.R.id.button_force_momentum_scan)?.setOnClickListener {
            try {
                android.util.Log.i("SettingsFragment", "🚀 FORÇANDO SCAN DE MOMENTUM - TESTE")
                Toast.makeText(context, "🚀 Iniciando scan de momentum... Verifique os logs!", Toast.LENGTH_LONG).show()
                
                // ✅ CORRETO: Usar MomentumWorkerFixed com intervalo do usuário
                lifecycleScope.launch {
                    try {
                        val prefs = com.example.criptotrader.data.preferences.SettingsPreferences(requireContext())
                        val scanInterval = prefs.getMomentumScanInterval()
                        com.example.criptotrader.worker.MomentumWorkerFixed.scheduleWork(requireContext(), scanInterval)
                        com.example.criptotrader.worker.MomentumWorkerFixed.testNow(requireContext())
                        
                        val config = prefs.getMomentumConfig()
                        val cooldown = prefs.getMomentumCooldownMinutes()
                        android.util.Log.d("SettingsFragment", "⚙️ Configurações REAIS:")
                        android.util.Log.d("SettingsFragment", "  - Intervalo de scan: ${scanInterval} min")
                        android.util.Log.d("SettingsFragment", "  - Cooldown: ${cooldown} min")
                        android.util.Log.d("SettingsFragment", "  - Score mínimo: ${config.minScore}")
                        android.util.Log.d("SettingsFragment", "  - Variação 5m: >= ${config.minPriceChange5m}%")
                        android.util.Log.d("SettingsFragment", "  - Variação 15m: >= ${config.minPriceChange15m}%")
                        android.util.Log.d("SettingsFragment", "  - Volume spike: >= ${config.minVolumeSpike}x")
                        android.util.Log.d("SettingsFragment", "  - Volume 24h: >= ${config.minVolume24h / 1_000_000}M USD")
                        
                        Toast.makeText(context, "✅ Scan iniciado! Aguarde 20-30s e veja logs!", Toast.LENGTH_LONG).show()
                    } catch (e: Exception) {
                        android.util.Log.e("SettingsFragment", "Erro ao forçar scan", e)
                        Toast.makeText(context, "Erro: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("SettingsFragment", "Erro ao forçar scan de momentum", e)
                Toast.makeText(context, "Erro ao forçar scan: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
        
        // Botão para abrir filtros de momentum
        binding.root.findViewById<android.view.View>(com.example.criptotrader.R.id.button_open_momentum_filters)?.setOnClickListener {
            try {
                val bottomSheet = MomentumFiltersBottomSheet()
                bottomSheet.show(parentFragmentManager, "MomentumFiltersBottomSheet")
            } catch (e: Exception) {
                Toast.makeText(context, "Erro ao abrir filtros: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }

        binding.root.findViewById<android.view.View>(com.example.criptotrader.R.id.button_open_trading_settings)?.setOnClickListener {
            try {
                val sheet = TradingSettingsBottomSheet()
                sheet.show(parentFragmentManager, "TradingSettingsBottomSheet")
            } catch (e: Exception) {
                Toast.makeText(context, "Erro ao abrir parâmetros de trading: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun openNotificationSettingsSafe() {
        try {
            val ctx = requireContext()
            // Android 8.0+ caminho direto para configuração de notificações do app
            val intentOreo = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intentOreo)
        } catch (e1: Exception) {
            try {
                // Fallback: tela de detalhes do aplicativo
                val intentDetails = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = android.net.Uri.parse("package:" + requireContext().packageName)
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intentDetails)
            } catch (e2: Exception) {
                try {
                    // Último fallback: configurações principais
                    val intentSettings = android.content.Intent(android.provider.Settings.ACTION_SETTINGS).apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(intentSettings)
                } catch (_: Exception) {
                    Toast.makeText(context, "Não foi possível abrir as configurações de notificações.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun observeViewModel() {
        // Observers de trading removidos desta tela
        settingsViewModel.notificationsEnabled.observe(viewLifecycleOwner) { _ -> /* mantido via botão do sistema */ }
        settingsViewModel.apiKey.observe(viewLifecycleOwner) { apiKey ->
            binding.editTextApiKey.setText(apiKey)
        }
        settingsViewModel.apiSecret.observe(viewLifecycleOwner) { apiSecret ->
            binding.editTextApiSecret.setText(apiSecret)
        }
        // Demais observers removidos
        settingsViewModel.message.observe(viewLifecycleOwner) { message ->
            if (message != null && message.isNotEmpty()) {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                settingsViewModel.clearMessage()
            }
        }
    }

    private fun updateTradingWorker(intervalMinutes: Int) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val tradingWorkRequest = PeriodicWorkRequestBuilder<TradingWorker>(
            intervalMinutes.toLong(), TimeUnit.MINUTES,
            (intervalMinutes / 3).toLong(), TimeUnit.MINUTES
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(requireContext()).enqueueUniquePeriodicWork(
            "TradingWorker",
            ExistingPeriodicWorkPolicy.REPLACE,
            tradingWorkRequest
        )
    }
    
    private fun notifyScannerToRefresh() {
        // Notifica o scanner para atualizar com as novas configurações
        // Usa um Intent para comunicar entre fragments
        val intent = android.content.Intent("com.example.criptotrader.SCANNER_REFRESH")
        requireContext().sendBroadcast(intent)
        android.util.Log.d("SettingsFragment", "Broadcast enviado para atualizar scanner")
    }
    
    /**
     * Carrega e mostra progresso atual
     */
    private fun loadMLProgress() {
        lifecycleScope.launch {
            try {
                val mlManager = MLTrainingManager(requireContext())
                val progress = mlManager.getDownloadProgress()
                
                val statusText = binding.root.findViewById<android.widget.TextView>(
                    com.example.criptotrader.R.id.text_ml_status
                )
                
                if (mlManager.isModelReady()) {
                    // Verificar se precisa retreinar
                    val lastTrainingDate = mlManager.getLastTrainingDate()
                    val needsRetraining = mlManager.needsRetraining()
                    
                    val statusMessage = if (needsRetraining && lastTrainingDate != null) {
                        val daysSince = (System.currentTimeMillis() - lastTrainingDate) / (24 * 60 * 60 * 1000)
                        "⚠️ Modelo treinado há $daysSince dias\nRETREINAR RECOMENDADO!"
                    } else if (lastTrainingDate != null) {
                        val date = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault())
                            .format(java.util.Date(lastTrainingDate))
                        // Pegar acurácia real do modelo
                        val accuracy = try {
                            val mlManager = com.example.criptotrader.data.ml.MLTrainingManager(requireContext())
                            (mlManager.mlPredictor.getModelAccuracy() * 100).toInt()
                        } catch (e: Exception) { 0 }
                        
                        if (accuracy > 0) {
                            "🎉 MODELO ML ATIVO!\n✅ Treinado em $date\n📊 Acurácia: $accuracy%\n🤖 Scanner usando IA"
                        } else {
                            "🎉 MODELO ML ATIVO!\n✅ Treinado em $date\n🤖 Scanner usando IA"
                        }
                    } else {
                        "🎉 MODELO ML ATIVO!\n✅ Scanner usando IA"
                    }
                    
                    statusText?.text = statusMessage
                    statusText?.textSize = 14f
                    statusText?.setTextColor(
                        androidx.core.content.ContextCompat.getColor(
                            requireContext(),
                            if (needsRetraining) android.R.color.holo_orange_dark else android.R.color.holo_green_dark
                        )
                    )
                } else if (progress.downloadedSymbols > 0) {
                    val remaining = progress.totalSymbols - progress.downloadedSymbols
                    statusText?.text = "📊 Progresso: ${progress.downloadedSymbols}/${progress.totalSymbols} moedas\n" +
                            "💾 ${progress.totalExamples} exemplos salvos\n" +
                            "⏳ Faltam $remaining moedas"
                    statusText?.textSize = 13f
                } else {
                    statusText?.text = "Status: Nenhuma moeda baixada ainda\nClique no botão acima para começar!"
                    statusText?.textSize = 13f
                }
                
            } catch (e: Exception) {
                // Ignorar erro
            }
        }
    }
    
    /**
     * Inicia download incremental + treinamento ML
     * Baixa 10 moedas por vez, pode ser chamado múltiplas vezes!
     */
    private fun startMLTraining() {
        val progressBar = binding.root.findViewById<android.widget.ProgressBar>(
            com.example.criptotrader.R.id.progress_ml_training
        )
        val progressText = binding.root.findViewById<android.widget.TextView>(
            com.example.criptotrader.R.id.text_ml_progress
        )
        val statusText = binding.root.findViewById<android.widget.TextView>(
            com.example.criptotrader.R.id.text_ml_status
        )
        val buttonTrain = binding.root.findViewById<com.google.android.material.button.MaterialButton>(
            com.example.criptotrader.R.id.button_train_ml
        )
        
        // Mostrar dialog simples
        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle("🤖 Download Incremental + ML")
            .setMessage(
                "SISTEMA INTELIGENTE:\n\n" +
                "✅ Baixa 10 moedas por vez (~3-10 min)\n" +
                "✅ Salva no banco automaticamente\n" +
                "✅ Pode clicar múltiplas vezes\n" +
                "✅ Continua de onde parou\n" +
                "✅ Baixa TODAS as moedas da Binance (~400)\n\n" +
                "Quando baixar TODAS, treina o modelo automaticamente!\n\n" +
                "Mantenha WiFi ativo."
            )
            .setPositiveButton("Baixar Próximas 10 Moedas") { _, _ ->
                lifecycleScope.launch {
                    try {
                        // Desabilitar botão
                        buttonTrain?.isEnabled = false
                        progressBar?.visibility = View.VISIBLE
                        progressBar?.progress = 0
                        progressText?.visibility = View.VISIBLE
                        progressText?.text = "0%"
                        statusText?.text = "Iniciando..."
                        statusText?.setTextColor(
                            androidx.core.content.ContextCompat.getColor(
                                requireContext(),
                                android.R.color.darker_gray
                            )
                        )
                        
                        val mlManager = MLTrainingManager(requireContext())
                        
                        // Usar modo INCREMENTAL
                        val result = mlManager.trainIncremental(
                            daysBack = 180  // 6 meses
                        ) { progress, message ->
                            // Atualizar UI com progresso
                            lifecycleScope.launch(Dispatchers.Main) {
                                if (progress >= 0) {
                                    progressBar?.progress = progress
                                    progressText?.text = "$progress%"
                                    statusText?.text = message
                                    
                                    // Mudar cor conforme progresso
                                    val color = when {
                                        progress < 30 -> android.R.color.holo_orange_dark
                                        progress < 70 -> android.R.color.holo_blue_dark
                                        else -> android.R.color.holo_green_dark
                                    }
                                    progressText?.setTextColor(
                                        androidx.core.content.ContextCompat.getColor(
                                            requireContext(),
                                            color
                                        )
                                    )
                                } else {
                                    // Erro
                                    statusText?.text = message
                                    statusText?.setTextColor(
                                        androidx.core.content.ContextCompat.getColor(
                                            requireContext(),
                                            android.R.color.holo_red_dark
                                        )
                                    )
                                }
                            }
                        }
                        
                        // Sucesso!
                        withContext(Dispatchers.Main) {
                            if (result.modelTrained) {
                                // ═══════════════════════════════════════════════
                                // MODELO TREINADO - MENSAGEM BEM DESTACADA!
                                // ═══════════════════════════════════════════════
                                
                                // Manter barra visível em 100% por 2 segundos
                                progressBar?.visibility = View.VISIBLE
                                progressBar?.progress = 100
                                progressText?.visibility = View.VISIBLE
                                progressText?.text = "100%"
                                progressText?.setTextColor(
                                    androidx.core.content.ContextCompat.getColor(
                                        requireContext(),
                                        android.R.color.holo_green_dark
                                    )
                                )
                                
                                // Pegar acurácia REAL do modelo
                                val realAccuracy = try {
                                    val mlManager = com.example.criptotrader.data.ml.MLTrainingManager(requireContext())
                                    (mlManager.mlPredictor.getModelAccuracy() * 100).toInt()
                                } catch (e: Exception) { 0 }
                                
                                // Mensagem GRANDE e CLARA com acurácia REAL
                                statusText?.text = if (realAccuracy > 0) {
                                    "🎉 MODELO ML TREINADO COM SUCESSO!\n" +
                                            "✅ Scanner agora usa IA\n" +
                                            "📊 Acurácia no treino: $realAccuracy%\n" +
                                            "🎯 Use o scanner para ver sugestões!"
                                } else {
                                    "🎉 MODELO ML TREINADO COM SUCESSO!\n" +
                                            "✅ Scanner agora usa IA\n" +
                                            "🎯 Use o scanner para ver sugestões!"
                                }
                                statusText?.textSize = 15f
                                statusText?.setTextColor(
                                    androidx.core.content.ContextCompat.getColor(
                                        requireContext(),
                                        android.R.color.holo_green_dark
                                    )
                                )
                                
                                // Toast GRANDE com acurácia real
                                val toastMessage = if (realAccuracy > 0) {
                                    "🎉 MODELO ML PRONTO!\n" +
                                    "Scanner agora usa IA.\n" +
                                    "📊 Acurácia no treino: $realAccuracy%"
                                } else {
                                    "🎉 MODELO ML PRONTO!\n" +
                                    "Scanner agora usa IA."
                                }
                                
                                Toast.makeText(
                                    context,
                                    toastMessage,
                                    Toast.LENGTH_LONG
                                ).show()
                                
                                // Esconder barra após 3 segundos
                                lifecycleScope.launch {
                                    kotlinx.coroutines.delay(3000)
                                    progressBar?.visibility = View.GONE
                                    progressText?.visibility = View.GONE
                                }
                                
                            } else {
                                // ═══════════════════════════════════════════════
                                // BATCH SALVO - Pode clicar de novo
                                // ═══════════════════════════════════════════════
                                
                                progressBar?.visibility = View.GONE
                                progressText?.visibility = View.GONE
                                
                                // Mensagem clara de progresso
                                val remaining = result.totalSymbols - result.downloadedSymbols
                                statusText?.text = "📊 Progresso: ${result.downloadedSymbols}/${result.totalSymbols} moedas\n" +
                                        "💾 ${result.totalExamples} exemplos salvos\n" +
                                        "⏳ Faltam ${remaining} moedas - CLIQUE DE NOVO!"
                                statusText?.textSize = 13f
                                statusText?.setTextColor(
                                    androidx.core.content.ContextCompat.getColor(
                                        requireContext(),
                                        android.R.color.holo_blue_dark
                                    )
                                )
                                
                                Toast.makeText(
                                    context,
                                    "✅ Batch salvo! ${result.downloadedSymbols}/${result.totalSymbols} moedas. Clique de novo!",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            
                            buttonTrain?.isEnabled = true
                        }
                        
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            progressBar?.visibility = View.GONE
                            progressText?.visibility = View.GONE
                            statusText?.text = "❌ Erro: ${e.message}"
                            statusText?.setTextColor(
                                androidx.core.content.ContextCompat.getColor(
                                    requireContext(),
                                    android.R.color.holo_red_dark
                                )
                            )
                            
                            Toast.makeText(
                                context,
                                "Erro ao treinar ML: ${e.message}",
                                Toast.LENGTH_LONG
                            ).show()
                            
                            buttonTrain?.isEnabled = true
                        }
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .create()
        
        dialog.show()
    }
    
    /**
     * Reseta APENAS o ML (não apaga trades, wallet, etc)
     */
    private fun resetMLOnly() {
        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle("🔄 Resetar Machine Learning")
            .setMessage(
                "Isso vai:\n\n" +
                "✅ Apagar progresso de download (moedas baixadas)\n" +
                "✅ Apagar modelo ML treinado\n" +
                "✅ Liberar espaço (~100MB)\n\n" +
                "❌ NÃO apaga trades, wallet, configurações\n\n" +
                "Use isso para retreinar o modelo com dados mais recentes.\n\n" +
                "Deseja continuar?"
            )
            .setPositiveButton("Resetar ML") { _, _ ->
                lifecycleScope.launch {
                    try {
                        val statusText = binding.root.findViewById<android.widget.TextView>(
                            com.example.criptotrader.R.id.text_ml_status
                        )
                        
                        statusText?.text = "Resetando ML..."
                        
                        val mlManager = MLTrainingManager(requireContext())
                        mlManager.resetProgress()
                        
                        statusText?.text = "Status: ML resetado. Clique para baixar dados novos!"
                        statusText?.setTextColor(
                            androidx.core.content.ContextCompat.getColor(
                                requireContext(),
                                android.R.color.darker_gray
                            )
                        )
                        
                        Toast.makeText(
                            context,
                            "✅ ML resetado! Pode baixar dados atualizados agora.",
                            Toast.LENGTH_LONG
                        ).show()
                        
                    } catch (e: Exception) {
                        Toast.makeText(
                            context,
                            "Erro ao resetar ML: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .create()
        
        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}