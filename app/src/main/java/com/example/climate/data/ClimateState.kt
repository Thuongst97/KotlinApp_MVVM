package com.example.climate.data

/**
 * Ảnh chụp trạng thái điều hòa tại một thời điểm.
 *
 * Dùng data class với các thuộc tính `val` (không đổi được) để mỗi lần thay đổi
 * là tạo ra một object mới bằng copy(). Nhờ vậy StateFlow và Compose nhận ra
 * "có giá trị mới" bằng cách so sánh equals(), không cần theo dõi từng trường.
 */
data class ClimateState(
    val isOn: Boolean = false,
    val temperatureC: Int = 22,
    val fanLevel: Int = 1,
)
