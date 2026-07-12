package com.dcmdj.app.debug

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Test screen để kiểm tra LeakCanary hoạt động
 * Tạo memory leak cố ý để test LeakCanary detection
 */

// Companion object này sẽ leak activity
object LeakedActivityHolder {
    var leakedActivity: Activity? = null
}

@Composable
fun LeakTestScreen() {
    val context = LocalContext.current
    var leakCreated by remember { mutableStateOf(false) }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "LeakCanary Test",
            style = MaterialTheme.typography.headlineMedium
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Text(
            text = if (leakCreated) {
                "✅ Memory leak đã được tạo!\n\n" +
                "1. Nhấn Back để thoát screen này\n" +
                "2. Đợi 5 giây\n" +
                "3. LeakCanary sẽ phát hiện leak\n" +
                "4. Xem notification hoặc Logcat"
            } else {
                "Nhấn nút bên dưới để tạo memory leak cố ý.\n\n" +
                "LeakCanary sẽ phát hiện và hiển thị notification."
            },
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Button(
            onClick = {
                // Tạo leak: static reference giữ activity
                LeakedActivityHolder.leakedActivity = context as? Activity
                leakCreated = true
            },
            enabled = !leakCreated
        ) {
            Text("Tạo Memory Leak")
        }
        
        if (leakCreated) {
            Spacer(modifier = Modifier.height(16.dp))
            
            Button(
                onClick = {
                    // Clear leak
                    LeakedActivityHolder.leakedActivity = null
                    leakCreated = false
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary
                )
            ) {
                Text("Clear Leak")
            }
        }
    }
}
