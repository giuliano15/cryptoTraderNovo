package com.example.criptotrader.ui.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.criptotrader.R
import com.example.criptotrader.data.database.entity.AutoBuyOrderEntity
import com.example.criptotrader.ui.autoops.AutoOpsListActivity

/**
 * Helper para notificações relacionadas às operações automáticas.
 */
object AutoOpsNotificationHelper {
    
    private const val CHANNEL_ID = "auto_ops_channel"
    private const val CHANNEL_NAME = "Operações Automáticas"
    private const val CHANNEL_DESCRIPTION = "Notificações sobre execução de operações automáticas"
    
    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESCRIPTION
                enableVibration(true)
                enableLights(true)
            }
            
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    fun showOperationExecutedNotification(
        context: Context,
        operation: AutoBuyOrderEntity,
        profitLoss: Double
    ) {
        val intent = Intent(context, AutoOpsListActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            operation.orderId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val isProfit = profitLoss > 0
        val title = if (isProfit) "✅ Operação Executada com Lucro!" else "⚠️ Operação Executada com Prejuízo"
        val message = "${operation.symbol}: ${if (isProfit) "Lucro" else "Prejuízo"} de R$ ${String.format("%.2f", kotlin.math.abs(profitLoss))}"
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("Operação automática executada:\n" +
                        "Símbolo: ${operation.symbol}\n" +
                        "Preço de compra: R$ ${String.format("%.2f", operation.entryValue)}\n" +
                        "Preço de venda: R$ ${String.format("%.2f", operation.sellTargetValue)}\n" +
                        "${if (isProfit) "Lucro" else "Prejuízo"}: R$ ${String.format("%.2f", kotlin.math.abs(profitLoss))}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setColor(if (isProfit) context.getColor(R.color.trader_profit) else context.getColor(R.color.trader_loss))
            .build()
        
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(operation.orderId.hashCode(), notification)
    }
    
    fun showOperationNearTargetNotification(
        context: Context,
        operation: AutoBuyOrderEntity,
        currentPrice: Double,
        progress: Int
    ) {
        val intent = Intent(context, AutoOpsListActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            operation.orderId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val title = "🎯 Operação Próxima do Alvo"
        val message = "${operation.symbol}: ${progress}% do alvo atingido (R$ ${String.format("%.2f", currentPrice)})"
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("Operação automática próxima da execução:\n" +
                        "Símbolo: ${operation.symbol}\n" +
                        "Preço atual: R$ ${String.format("%.2f", currentPrice)}\n" +
                        "Preço alvo: R$ ${String.format("%.2f", operation.sellTargetValue)}\n" +
                        "Progresso: ${progress}%"))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setColor(context.getColor(R.color.primary_color))
            .build()
        
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(operation.orderId.hashCode() + 1000, notification) // ID diferente para não conflitar
    }
    
    fun showOperationPausedNotification(
        context: Context,
        operation: AutoBuyOrderEntity
    ) {
        val intent = Intent(context, AutoOpsListActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            operation.orderId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val title = "⏸️ Operação Pausada"
        val message = "${operation.symbol}: Operação automática foi pausada"
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("Operação automática pausada:\n" +
                        "Símbolo: ${operation.symbol}\n" +
                        "Preço de compra: R$ ${String.format("%.2f", operation.entryValue)}\n" +
                        "Preço de venda: R$ ${String.format("%.2f", operation.sellTargetValue)}\n" +
                        "Você pode reativar a operação a qualquer momento."))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setColor(context.getColor(R.color.trader_loss))
            .build()
        
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(operation.orderId.hashCode() + 2000, notification) // ID diferente
    }
    
    fun showDailySummaryNotification(
        context: Context,
        totalOperations: Int,
        totalProfit: Double,
        executedToday: Int
    ) {
        val intent = Intent(context, AutoOpsListActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val title = "📊 Resumo Diário - Operações Automáticas"
        val message = "${executedToday} operações executadas hoje. Lucro total: R$ ${String.format("%.2f", totalProfit)}"
        
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle()
                .bigText("Resumo do dia:\n" +
                        "Operações ativas: ${totalOperations}\n" +
                        "Executadas hoje: ${executedToday}\n" +
                        "Lucro total: R$ ${String.format("%.2f", totalProfit)}\n" +
                        "Continue acompanhando suas operações automáticas!"))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setColor(context.getColor(R.color.primary_color))
            .build()
        
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(9999, notification) // ID fixo para resumo diário
    }
}
