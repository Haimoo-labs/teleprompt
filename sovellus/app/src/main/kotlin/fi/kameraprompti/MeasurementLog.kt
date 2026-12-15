package fi.kameraprompti

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import android.os.Build
import fi.kameraprompti.core.Device
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import androidx.core.content.FileProvider
import fi.kameraprompti.core.LogRow
import java.io.File
import java.io.IOException

object MeasurementLog {
    private val writer = Handler(HandlerThread("Mittausloki").apply { start() }.looper)
    private val main = Handler(Looper.getMainLooper())
    private var failed = false

    private val device = Device(BuildConfig.VERSION_NAME, Build.MODEL, Build.VERSION.RELEASE)
    private fun file(context: Context) = File(context.filesDir, "mittaukset/Kameraprompti-${BuildConfig.VERSION_NAME}.csv")

    fun append(context: Context, row: LogRow) {
        val file = file(context)
        val app = context.applicationContext
        writer.post {
            try {
                file.parentFile?.mkdirs()
                if (!file.exists()) file.writeText(LogRow.HEADER + "\n")
                file.appendText(row.csv(device) + "\n")
                failed = false
            } catch (_: IOException) {
                if (!failed) main.post { Toast.makeText(app, "Mittauslokin kirjoitus epäonnistui.", Toast.LENGTH_LONG).show() }
                failed = true
            }
        }
    }

    fun clear(context: Context) {
        val file = file(context)
        writer.post {
            val cleared = !file.exists() || file.delete()
            main.post {
                Toast.makeText(context, if (cleared) "Mittausloki tyhjennetty." else "Tyhjennys epäonnistui.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun share(context: Context) {
        val file = file(context)
        // Odota ennen jakamista myös viimeksi jonoon jääneitä rivejä.
        writer.post { main.post { shareReady(context, file) } }
    }

    private fun shareReady(context: Context, file: File) {
        if (!file.exists()) {
            Toast.makeText(context, "Mittauksia ei ole vielä.", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.loki", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/csv")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(file.name, uri)
        context.startActivity(Intent.createChooser(send, "Jaa mittausloki"))
    }
}
