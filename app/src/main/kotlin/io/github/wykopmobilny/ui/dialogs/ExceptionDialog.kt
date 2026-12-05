package io.github.wykopmobilny.ui.dialogs

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import io.github.aakira.napier.Napier
import io.github.wykopmobilny.R
import io.github.wykopmobilny.api.errorhandler.WykopExceptionParser
import io.github.wykopmobilny.base.BaseActivity
import io.github.wykopmobilny.domain.errorhandling.KnownError
import io.github.wykopmobilny.ui.modules.twofactor.TwoFactorAuthorizationActivity
import okio.IOException
import retrofit2.HttpException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

fun Context.showExceptionDialog(throwable: Throwable) {
    if (this is BaseActivity && isRunning) {
        if (throwable is KnownError.TwoFactorAuthorizationRequired) {
            exceptionDialog(
                throwable = throwable,
                onPositive = R.string.open_2fa to { startActivity(TwoFactorAuthorizationActivity.createIntent(this)) },
            )
        } else {
            exceptionDialog(throwable = throwable)
        }.show()
    }
    when (throwable) {
        is KnownError -> Napier.i("Known error", throwable)
        is SSLException -> Napier.e("SSL error", throwable)
        is IOException -> Napier.w("IO error", throwable)
        else -> Napier.e("Unknown error", throwable)
    }
}

/**
 * Wariant dla ekranow, ktore po bledzie maja sie zamknac (np. zgloszenie): dialog
 * pokazujemy na kazdej zywej Activity (nie tylko BaseActivity), a [onDismiss]
 * wolamy dopiero po jego zamknieciu - wczesniej `finish()` zaraz po show() zabijal
 * dialog i uzytkownik widzial, ze "nic sie nie dzieje".
 */
fun Activity.showExceptionDialog(
    throwable: Throwable,
    onDismiss: () -> Unit,
) {
    Napier.w("Error with dismiss callback", throwable)
    if (isFinishing || isDestroyed) {
        onDismiss()
        return
    }
    exceptionDialog(throwable = throwable)
        .apply { setOnDismissListener { onDismiss() } }
        .show()
}

private fun Context.exceptionDialog(
    throwable: Throwable,
    onPositive: Pair<Int, () -> Unit> = android.R.string.ok to { },
): AlertDialog {
    val message =
        when {
            throwable is WykopExceptionParser.WykopApiException -> "${throwable.message} (${throwable.code})"
            throwable is HttpException -> parseHttpExceptionMessage(throwable)
            // Zamiast surowego "CertPathValidatorException: Trust anchor..." - zrozumialy komunikat.
            throwable is SSLHandshakeException -> getString(R.string.error_ssl_handshake)
            throwable.message.isNullOrEmpty() -> throwable.toString()
            else -> throwable.message
        }
    val builder =
        AlertDialog.Builder(this).apply {
            setTitle(context.getString(R.string.error_occured))
            setMessage(message)
            setPositiveButton(onPositive.first) { _, _ -> onPositive.second() }
        }

    return builder.create()
}

private fun parseHttpExceptionMessage(e: HttpException): String {
    val errorBody = e.response()?.errorBody()
    if (errorBody != null) {
        try {
            val json = errorBody.string()
            val messageMatch = Regex(""""message"\s*:\s*"([^"]+)"""").find(json)
            if (messageMatch != null) {
                return "${messageMatch.groupValues[1]} (${e.code()})"
            }
        } catch (ex: java.io.IOException) {
            Napier.w("Failed to parse HttpException error body", ex)
        }
    }
    return "HTTP ${e.code()} ${e.message()}"
}
