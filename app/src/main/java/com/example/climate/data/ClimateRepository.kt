package com.example.climate.data

/**
 * Hợp đồng giữa ViewModel và nguồn dữ liệu điều hòa.
 *
 * ViewModel chỉ biết interface này, không biết dữ liệu là giả hay thật.
 * Muốn nối xe thật thì viết một class khác implement interface, ViewModel giữ nguyên.
 */
interface ClimateRepository {
    /** Đọc trạng thái hiện tại của điều hòa. */
    fun getState(): ClimateState

    /** Ghi trạng thái mới xuống điều hòa. */
    fun setState(newState: ClimateState)
}
