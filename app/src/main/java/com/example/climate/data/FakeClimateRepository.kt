package com.example.climate.data

/**
 * Điều hòa giả lập: chỉ giữ trạng thái trong RAM, không chạm tới phần cứng xe.
 *
 * Giá trị khởi tạo mặc định lấy từ ClimateState(): tắt, 22 độ, quạt mức 1.
 */
class FakeClimateRepository(
    initialState: ClimateState = ClimateState(),
) : ClimateRepository {

    // private: bên ngoài chỉ đọc/ghi qua hai hàm của interface
    private var currentState: ClimateState = initialState

    override fun getState(): ClimateState = currentState

    override fun setState(newState: ClimateState) {
        currentState = newState
    }
}
