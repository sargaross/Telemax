package app.telemax.unified

import android.content.Context
import io.github.tdlibandroid.ktx.TdClient
import io.github.tdlibandroid.ktx.authStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import java.io.File

/**
 * Direct Telegram user-client transport.
 *
 * The official Telegram app is not required. The caller must supply an API ID/hash
 * registered at my.telegram.org and collect the exposed authorization state.
 * Credentials are deliberately not embedded in source control.
 */
class TelegramTdlibClient(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tdClient: TdClient? = null

    private val _authorization = MutableStateFlow("Не подключён")
    val authorization: StateFlow<String> = _authorization.asStateFlow()

    fun connect(apiId: Int, apiHash: String) {
        require(apiId > 0) { "Telegram API ID must be a positive integer" }
        require(apiHash.isNotBlank()) { "Telegram API hash is required" }
        check(tdClient == null) { "Telegram client is already initialized" }

        System.loadLibrary("tdjni")
        val client = TdClient(
            filesDir = File(appContext.filesDir, "tdlib").absolutePath,
            verbosityLevel = 1,
            apiId = apiId,
            apiHash = apiHash
        )
        tdClient = client

        scope.launch {
            client.authStateFlow().collect { state ->
                _authorization.value = when (state) {
                    is TdApi.AuthorizationStateWaitPhoneNumber -> "Ожидает номер телефона"
                    is TdApi.AuthorizationStateWaitCode -> "Ожидает код подтверждения"
                    is TdApi.AuthorizationStateWaitPassword -> "Ожидает пароль двухэтапной проверки"
                    is TdApi.AuthorizationStateReady -> "Telegram подключён"
                    is TdApi.AuthorizationStateLoggingOut -> "Выполняется выход"
                    is TdApi.AuthorizationStateClosing -> "Закрытие соединения"
                    is TdApi.AuthorizationStateClosed -> "Соединение закрыто"
                    is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> "Ожидает подтверждение на другом устройстве"
                    is TdApi.AuthorizationStateWaitEmailAddress -> "Ожидает адрес электронной почты"
                    is TdApi.AuthorizationStateWaitEmailCode -> "Ожидает код из электронной почты"
                    else -> "Подготовка соединения Telegram"
                }
            }
        }
        client.init()
    }

    suspend fun submitPhoneNumber(phoneNumber: String) {
        require(phoneNumber.isNotBlank())
        requireNotNull(tdClient) { "Connect Telegram first" }
            .send(TdApi.SetAuthenticationPhoneNumber(phoneNumber, null))
    }

    suspend fun submitCode(code: String) {
        require(code.isNotBlank())
        requireNotNull(tdClient) { "Connect Telegram first" }
            .send(TdApi.CheckAuthenticationCode(code))
    }

    suspend fun submitPassword(password: String) {
        require(password.isNotBlank())
        requireNotNull(tdClient) { "Connect Telegram first" }
            .send(TdApi.CheckAuthenticationPassword(password))
    }

    fun close() {
        tdClient?.close()
        tdClient = null
        scope.cancel()
        _authorization.value = "Не подключён"
    }
}
