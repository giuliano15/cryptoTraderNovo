package com.example.criptotrader.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.example.criptotrader.data.preferences.SettingsPreferences
import com.example.criptotrader.databinding.BottomSheetMomentumFiltersBinding
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MomentumFiltersBottomSheet : BottomSheetDialogFragment() {

    private var _binding: BottomSheetMomentumFiltersBinding? = null
    private val binding get() = _binding!!
    
    private lateinit var settingsPreferences: SettingsPreferences

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetMomentumFiltersBinding.inflate(inflater, container, false)
        settingsPreferences = SettingsPreferences(requireContext())
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupSliders()
        setupButtons()
        loadCurrentValues()
    }

    private fun setupSliders() {
        // Slider de ganho mínimo
        binding.sliderMinGain.addOnChangeListener { _, value, _ ->
            binding.textMinGainValue.text = "${value}%"
        }
        
        // Slider de volume mínimo
        binding.sliderMinVolume.addOnChangeListener { _, value, _ ->
            binding.textMinVolumeValue.text = "${value}x"
        }
        
        // Slider de período de análise
        binding.sliderTimePeriod.addOnChangeListener { _, value, _ ->
            binding.textTimePeriodValue.text = "${value.toInt()} min"
        }
        
        // Slider de capitalização mínima
        binding.sliderMinMarketCap.addOnChangeListener { _, value, _ ->
            val marketCapText = when {
                value < 0.5 -> "10M USD"
                value < 1.0 -> "100M USD"
                value < 2.0 -> "1B USD"
                value < 3.0 -> "10B USD"
                else -> "100B USD"
            }
            binding.textMinMarketCapValue.text = marketCapText
        }
    }

    private fun setupButtons() {
        binding.buttonCloseFilters.setOnClickListener {
            dismiss()
        }

        binding.buttonResetFilters.setOnClickListener {
            resetToDefaults()
        }

        binding.buttonApplyFilters.setOnClickListener {
            applyFilters()
        }
        
        // Switch de análise ampliada
        binding.switchExpandedAnalysis.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                // Aviso sobre análise ampliada
                android.widget.Toast.makeText(
                    context, 
                    "⚠️ Análise ampliada ativada! Mais oportunidades, mas maior uso de CPU/bateria", 
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
        
        // Botão de ajuda (lâmpada) - Abre Dialog
        binding.buttonShowInfo.setOnClickListener {
            showTipsDialog()
        }
        
        // Botão de configurações de tempo
        binding.buttonTimeSettings.setOnClickListener {
            showTimeSettingsDialog()
        }
    }

    private fun loadCurrentValues() {
        lifecycleScope.launch {
            val minGain = settingsPreferences.getMinGainPercentage()
            val minVolume = settingsPreferences.getMinVolumeMultiplier()
            val timePeriod = settingsPreferences.getAnalysisTimePeriod()
            val minMarketCap = settingsPreferences.getMinMarketCap()
            val expandedAnalysis = settingsPreferences.getExpandedAnalysis()
            
            withContext(Dispatchers.Main) {
                binding.sliderMinGain.value = minGain
                binding.sliderMinVolume.value = minVolume
                binding.sliderTimePeriod.value = timePeriod.toFloat()
                binding.sliderMinMarketCap.value = minMarketCap
                binding.switchExpandedAnalysis.isChecked = expandedAnalysis
            }
        }
    }

    private fun resetToDefaults() {
        binding.sliderMinGain.value = 2.5f
        binding.sliderMinVolume.value = 1.5f
        binding.sliderTimePeriod.value = 15f
        binding.sliderMinMarketCap.value = 1.0f
        binding.switchExpandedAnalysis.isChecked = false
        
        Toast.makeText(context, "Filtros resetados para padrão", Toast.LENGTH_SHORT).show()
    }

    private fun applyFilters() {
        lifecycleScope.launch {
            val minGain = binding.sliderMinGain.value
            val minVolume = binding.sliderMinVolume.value
            val timePeriod = binding.sliderTimePeriod.value.toInt()
            val minMarketCap = binding.sliderMinMarketCap.value
            val expandedAnalysis = binding.switchExpandedAnalysis.isChecked
            
            settingsPreferences.setMinGainPercentage(minGain)
            settingsPreferences.setMinVolumeMultiplier(minVolume)
            settingsPreferences.setAnalysisTimePeriod(timePeriod)
            settingsPreferences.setMinMarketCap(minMarketCap)
            settingsPreferences.setExpandedAnalysis(expandedAnalysis)
            
            withContext(Dispatchers.Main) {
                val message = if (expandedAnalysis) {
                    "✅ Filtros aplicados! Análise ampliada ativada"
                } else {
                    "✅ Filtros aplicados! Analisando top gainers"
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                dismiss()
            }
        }
    }

    private fun showTimeSettingsDialog() {
        lifecycleScope.launch {
            val scanInterval = settingsPreferences.getMomentumScanInterval()
            val cooldown = settingsPreferences.getMomentumCooldownMinutes()
            val expiration = settingsPreferences.getMomentumExpirationHours()
            
            withContext(Dispatchers.Main) {
                val dialogView = LayoutInflater.from(requireContext()).inflate(
                    android.R.layout.simple_list_item_1, null
                )
                
                // Criar layout customizado para o dialog
                val layout = android.widget.LinearLayout(requireContext()).apply {
                    orientation = android.widget.LinearLayout.VERTICAL
                    setPadding(60, 40, 60, 40)
                }
                
                // Título com botão de ajuda
                val titleLayout = android.widget.LinearLayout(requireContext()).apply {
                    orientation = android.widget.LinearLayout.HORIZONTAL
                    setPadding(0, 0, 0, 20)
                }
                
                titleLayout.addView(android.widget.TextView(requireContext()).apply {
                    text = "⚙️ Configurações de Tempo"
                    textSize = 20f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        0,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    )
                })
                
                titleLayout.addView(com.google.android.material.button.MaterialButton(requireContext()).apply {
                    text = "?"
                    textSize = 18f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    layoutParams = android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    setOnClickListener {
                        showTimeConfigHelpDialog()
                    }
                })
                
                layout.addView(titleLayout)
                
                // Frequência
                var newScanInterval = scanInterval
                layout.addView(android.widget.TextView(requireContext()).apply {
                    text = "⏰ Frequência de Verificação: ${newScanInterval} min"
                    textSize = 14f
                    setPadding(0, 0, 0, 8)
                })
                val scanSlider = com.google.android.material.slider.Slider(requireContext()).apply {
                    valueFrom = 1f
                    valueTo = 15f
                    value = scanInterval.toFloat()
                    stepSize = 1f
                    addOnChangeListener { _, v, _ -> 
                        newScanInterval = v.toInt()
                        (parent as? android.view.ViewGroup)?.getChildAt(1)?.let {
                            (it as? android.widget.TextView)?.text = "⏰ Frequência de Verificação: ${newScanInterval} min"
                        }
                    }
                }
                layout.addView(scanSlider)
                
                layout.addView(android.widget.TextView(requireContext()).apply {
                    text = "A cada quantos minutos verificar o mercado"
                    textSize = 11f
                    alpha = 0.6f
                    setPadding(0, 0, 0, 32)
                })
                
                // Cooldown
                var newCooldown = cooldown
                layout.addView(android.widget.TextView(requireContext()).apply {
                    text = "⏳ Cooldown: ${newCooldown} min"
                    textSize = 14f
                    setPadding(0, 0, 0, 8)
                })
                val cooldownSlider = com.google.android.material.slider.Slider(requireContext()).apply {
                    valueFrom = 5f
                    valueTo = 120f
                    value = cooldown.toFloat()
                    stepSize = 5f
                    addOnChangeListener { _, v, _ ->
                        newCooldown = v.toInt()
                        (parent as? android.view.ViewGroup)?.getChildAt(4)?.let {
                            (it as? android.widget.TextView)?.text = "⏳ Cooldown: ${newCooldown} min"
                        }
                    }
                }
                layout.addView(cooldownSlider)
                
                layout.addView(android.widget.TextView(requireContext()).apply {
                    text = "Intervalo mínimo para notificar a mesma moeda novamente"
                    textSize = 11f
                    alpha = 0.6f
                    setPadding(0, 0, 0, 32)
                })
                
                // Expiração
                var newExpiration = expiration
                layout.addView(android.widget.TextView(requireContext()).apply {
                    text = "🗑️ Expiração: ${newExpiration}h"
                    textSize = 14f
                    setPadding(0, 0, 0, 8)
                })
                val expirationSlider = com.google.android.material.slider.Slider(requireContext()).apply {
                    valueFrom = 1f
                    valueTo = 24f
                    value = expiration.toFloat()
                    stepSize = 1f
                    addOnChangeListener { _, v, _ ->
                        newExpiration = v.toInt()
                        (parent as? android.view.ViewGroup)?.getChildAt(7)?.let {
                            (it as? android.widget.TextView)?.text = "🗑️ Expiração: ${newExpiration}h"
                        }
                    }
                }
                layout.addView(expirationSlider)
                
                layout.addView(android.widget.TextView(requireContext()).apply {
                    text = "Quanto tempo manter alertas no histórico"
                    textSize = 11f
                    alpha = 0.6f
                    setPadding(0, 0, 0, 16)
                })
                
                // Dialog
                com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setView(layout)
                    .setPositiveButton("Salvar") { _, _ ->
                        lifecycleScope.launch {
                            settingsPreferences.setMomentumScanInterval(newScanInterval)
                            settingsPreferences.setMomentumCooldownMinutes(newCooldown)
                            settingsPreferences.setMomentumExpirationHours(newExpiration)
                            
                            // Reagendar worker com novo intervalo
                            com.example.criptotrader.worker.MomentumWorkerFixed.scheduleWork(requireContext(), newScanInterval)
                            
                            withContext(Dispatchers.Main) {
                                Toast.makeText(
                                    context,
                                    "✅ Tempo configurado!\nVerifica: ${newScanInterval}min | Cooldown: ${newCooldown}min | Expira: ${newExpiration}h",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
        }
    }
    
    private fun showTimeConfigHelpDialog() {
        val helpText = """
            ⏰ FREQUÊNCIA DE VERIFICAÇÃO
            A cada quantos minutos o app verifica o mercado da Binance.
            
            Exemplo: 5 min = Verifica às 15:00, 15:05, 15:10...
            • Menor = Detecta boom mais rápido (⚠️ mais bateria)
            • Maior = Economiza bateria (⚠️ pode perder oportunidades)
            Recomendado: 5 min
            
            ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            
            ⏱️ JANELA DE ANÁLISE
            Quanto tempo atrás o app analisa para calcular variação %.
            
            Exemplo: 15 min = Compara preço de 15min atrás com agora
            • Menor = Detecta movimentos recentes (mais sensível)
            • Maior = Tendências consolidadas (mais confiável)
            Recomendado: 15 min
            
            ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            
            ⏳ COOLDOWN
            Tempo mínimo para notificar a MESMA moeda novamente.
            
            Exemplo: 30 min = DOGE notificado às 15:00, próximo alerta só às 15:30
            • Menor = Mais notificações da mesma moeda (pode virar spam)
            • Maior = Menos spam (⚠️ pode perder novos momentums)
            Recomendado: 30 min (2 alertas/hora máximo)
            
            ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            
            🗑️ EXPIRAÇÃO
            Quanto tempo alertas ficam salvos no histórico.
            
            Exemplo: 1h = Alertas de 14:00 são apagados às 15:00
            • Menor = Banco limpo, só alertas recentes
            • Maior = Histórico completo do dia
            Recomendado: 1h (momentum é curto prazo)
            
            ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            
            💡 DIFERENÇA IMPORTANTE:
            
            Frequência ≠ Janela
            • Frequência = Com que FREQUÊNCIA verifica
            • Janela = Quanto tempo ATRÁS analisa
            
            Exemplo:
            Frequência 5min, Janela 15min:
            15:00 → Verifica, analisa 14:45-15:00
            15:05 → Verifica, analisa 14:50-15:05
            15:10 → Verifica, analisa 14:55-15:10
        """.trimIndent()
        
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("❓ Ajuda - Configurações de Tempo")
            .setMessage(helpText)
            .setPositiveButton("Entendi", null)
            .show()
    }
    
    private fun showTipsDialog() {
        val dialog = androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("💡 Dicas de Configuração")
            .setMessage(
                "📈 Ganho Mínimo:\n" +
                "• Valores altos = menos alertas, mas maior qualidade\n" +
                "• Valores baixos = mais alertas, mas maior ruído\n\n" +
                "📊 Volume Mínimo:\n" +
                "• Valores baixos = mais oportunidades\n" +
                "• Valores altos = apenas moedas com muito volume\n\n" +
                "⏱️ Período de Análise:\n" +
                "• Tempos menores = detecção mais rápida\n" +
                "• Tempos maiores = análise mais profunda\n\n" +
                "🔍 Análise Ampliada:\n" +
                "• OFF = Top 30 criptos (economia de bateria)\n" +
                "• ON = Até 100 criptos (mais oportunidades)"
            )
            .setPositiveButton("Entendi") { dialog, _ ->
                dialog.dismiss()
            }
            .create()
        
        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
