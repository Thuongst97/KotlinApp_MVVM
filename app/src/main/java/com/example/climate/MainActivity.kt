package com.example.climate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.climate.data.FakeClimateRepository
import com.example.climate.ui.climate.ClimateScreen
import com.example.climate.ui.climate.ClimateTheme
import com.example.climate.ui.climate.ClimateViewModel

/**
 * Điểm vào của app: chỉ nối các phần lại với nhau, không chứa logic.
 */
class MainActivity : ComponentActivity() {

    // "by viewModels" lấy ViewModel từ hệ thống thay vì tự new:
    // khi Activity bị tạo lại, ta nhận lại đúng ViewModel cũ cùng trạng thái của nó.
    // Factory chỉ được gọi lần đầu nên FakeClimateRepository chỉ được tạo một lần.
    private val viewModel: ClimateViewModel by viewModels {
        ClimateViewModel.factory(FakeClimateRepository())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Cho app vẽ tràn dưới thanh hệ thống; phần né thanh do WindowInsets trong ClimateContent lo
        enableEdgeToEdge()
        setContent {
            ClimateTheme {
                ClimateScreen(viewModel)
            }
        }
    }
}
