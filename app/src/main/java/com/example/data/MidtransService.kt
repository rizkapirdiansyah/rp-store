package com.example.data

import com.example.BuildConfig
import com.example.model.Order
import com.example.model.PaymentStatus
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class MidtransItemPayload(
    val id: String,
    val name: String,
    val price: Long,
    val quantity: Int
)

@JsonClass(generateAdapter = true)
data class MidtransCustomerPayload(
    @Json(name = "first_name") val firstName: String,
    val email: String,
    val phone: String
)

@JsonClass(generateAdapter = true)
data class MidtransTransactionRequest(
    @Json(name = "order_id") val orderId: String,
    @Json(name = "gross_amount") val grossAmount: Long,
    val customer: MidtransCustomerPayload,
    val items: List<MidtransItemPayload>,
    @Json(name = "payment_method") val paymentMethod: String
)

@JsonClass(generateAdapter = true)
data class MidtransTransactionResponse(
    val token: String = "",
    @Json(name = "redirect_url") val redirectUrl: String = ""
)

@JsonClass(generateAdapter = true)
data class MidtransStatusResponse(
    @Json(name = "order_id") val orderId: String = "",
    @Json(name = "transaction_status") val transactionStatus: String = ""
)

interface MidtransMerchantApi {
    @POST("transactions")
    suspend fun createSnapTransaction(
        @Header("X-Midtrans-Client-Key") clientKey: String,
        @Body request: MidtransTransactionRequest
    ): MidtransTransactionResponse

    @GET("transactions/{orderId}/status")
    suspend fun getTransactionStatus(
        @Header("X-Midtrans-Client-Key") clientKey: String,
        @Path("orderId") orderId: String
    ): MidtransStatusResponse
}

sealed interface MidtransCheckoutResult {
    data class SnapReady(val token: String, val redirectUrl: String) : MidtransCheckoutResult
    data class ConfigRequired(val missingKeys: List<String>, val detail: String) : MidtransCheckoutResult
    data class Error(val message: String) : MidtransCheckoutResult
}

data class MidtransConfigStatus(
    val isClientKeyConfigured: Boolean,
    val isMerchantServerConfigured: Boolean
) {
    val isFullyConfigured: Boolean
        get() = isClientKeyConfigured && isMerchantServerConfigured

    val missingFields: List<String>
        get() = buildList {
            if (!isClientKeyConfigured) add("MIDTRANS_CLIENT_KEY")
            if (!isMerchantServerConfigured) add("MIDTRANS_MERCHANT_SERVER_URL")
        }
}

class MidtransRepository(
    private val clientKey: String = BuildConfig.MIDTRANS_CLIENT_KEY,
    private val merchantServerUrl: String = BuildConfig.MIDTRANS_MERCHANT_SERVER_URL
) {
    fun getConfigStatus(): MidtransConfigStatus {
        val validClientKey = clientKey.isNotBlank() && !clientKey.contains("YOUR_CLIENT_KEY", ignoreCase = true)
        val validServerUrl = merchantServerUrl.isNotBlank() &&
            merchantServerUrl.startsWith("https://") &&
            !merchantServerUrl.contains("example.com", ignoreCase = true)
        return MidtransConfigStatus(
            isClientKeyConfigured = validClientKey,
            isMerchantServerConfigured = validServerUrl
        )
    }

    private fun buildApi(): MidtransMerchantApi {
        val normalizedUrl = if (merchantServerUrl.endsWith("/")) merchantServerUrl else "$merchantServerUrl/"
        val logging = HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
        }
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        return Retrofit.Builder()
            .baseUrl(normalizedUrl)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(MidtransMerchantApi::class.java)
    }

    suspend fun createSnapSession(order: Order): MidtransCheckoutResult {
        val status = getConfigStatus()
        if (!status.isFullyConfigured) {
            return MidtransCheckoutResult.ConfigRequired(
                missingKeys = status.missingFields,
                detail = "Order saved as Awaiting Payment. Configure ${status.missingFields.joinToString(" & ")} in AI Studio Secrets to launch live Midtrans Snap checkout."
            )
        }

        return try {
            val api = buildApi()
            val itemsPayload = order.items.map { item ->
                MidtransItemPayload(
                    id = item.productId,
                    name = item.productName.take(50),
                    price = item.unitPriceIdr,
                    quantity = item.quantity.toInt().coerceAtLeast(1)
                )
            }
            val request = MidtransTransactionRequest(
                orderId = order.orderNumber,
                grossAmount = order.totalIdr,
                customer = MidtransCustomerPayload(
                    firstName = order.recipientName,
                    email = order.customerEmail,
                    phone = order.recipientPhone
                ),
                items = itemsPayload,
                paymentMethod = order.paymentMethod
            )
            val response = api.createSnapTransaction(clientKey = clientKey, request = request)
            if (response.token.isBlank() || response.redirectUrl.isBlank()) {
                MidtransCheckoutResult.Error("Midtrans backend returned an incomplete Snap response.")
            } else {
                MidtransCheckoutResult.SnapReady(
                    token = response.token,
                    redirectUrl = response.redirectUrl
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            MidtransCheckoutResult.Error(e.localizedMessage ?: "Failed to initialize Midtrans Snap session.")
        }
    }

    suspend fun checkPaymentStatus(orderNumber: String): Result<PaymentStatus> {
        val status = getConfigStatus()
        if (!status.isFullyConfigured) {
            return Result.failure(
                IllegalStateException("Missing ${status.missingFields.joinToString(", ")} in Secrets.")
            )
        }
        return try {
            val api = buildApi()
            val response = api.getTransactionStatus(clientKey = clientKey, orderId = orderNumber)
            val mapped = when (response.transactionStatus.lowercase()) {
                "settlement", "capture" -> PaymentStatus.PAID
                "expire" -> PaymentStatus.EXPIRED
                "cancel", "deny", "failure" -> PaymentStatus.FAILED
                else -> PaymentStatus.PENDING_PAYMENT
            }
            Result.success(mapped)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
