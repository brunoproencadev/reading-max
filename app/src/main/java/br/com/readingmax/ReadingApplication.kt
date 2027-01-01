package br.com.readingmax

import android.app.Application
import android.os.SystemClock
import android.provider.Settings
import androidx.room.Room
import br.com.readingmax.data.LibraryRepository
import br.com.readingmax.data.PhotoFiles
import br.com.readingmax.data.ReadingDatabase
import br.com.readingmax.domain.ClockSample
import br.com.readingmax.data.artwork.artworkClient
import coil.ImageLoader
import coil.ImageLoaderFactory

class ReadingApplication : Application(), ImageLoaderFactory {
    internal val widgets by lazy { br.com.readingmax.widget.WidgetUpdates(this) }
    override fun newImageLoader() = ImageLoader.Builder(this).okHttpClient { artworkClient() }.build()
    internal val database by lazy { Room.databaseBuilder(this, ReadingDatabase::class.java, "reading-max.db").build() }
    val repository by lazy { LibraryRepository(database, PhotoFiles(this)) }

    private val boot by lazy { Settings.Global.getInt(contentResolver, Settings.Global.BOOT_COUNT, -1) }
    fun sample() = ClockSample(SystemClock.elapsedRealtime(), boot, System.currentTimeMillis())
}
