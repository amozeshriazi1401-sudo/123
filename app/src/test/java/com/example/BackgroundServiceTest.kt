package com.example

import android.app.Application
import android.content.Intent
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import com.example.data.CompressConfig
import com.example.data.CompressSourceInfo
import com.example.data.VideoClip
import com.example.data.VideoProject
import com.example.media.BackgroundProcessingManager
import com.example.media.MediaProcessingService
import com.example.media.PendingJobRequest
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@UnstableApi
@Config(sdk = [36])
class BackgroundServiceTest {

    @Test
    fun `MainActivity launches cleanly`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertNotNull(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    fun `MediaProcessingService starts export without crashing`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val clip = VideoClip(
            uriString = "file:///tmp/nonexistent_test.mp4",
            displayName = "clip1",
            durationMs = 5000L,
            fileSizeBytes = 1_000_000L
        )
        val project = VideoProject(title = "Test", clips = listOf(clip))
        BackgroundProcessingManager.startExportJob(app, project, null)

        val intent = Intent(app, MediaProcessingService::class.java).apply {
            action = MediaProcessingService.ACTION_START_EXPORT
        }
        val controller = Robolectric.buildService(MediaProcessingService::class.java, intent)
        controller.create()
        controller.startCommand(0, 1)
        controller.destroy()
    }

    @Test
    fun `MediaProcessingService starts compression without crashing`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val source = CompressSourceInfo(
            uriString = "file:///tmp/nonexistent_test.mp4",
            displayName = "vid",
            durationMs = 5000L,
            fileSizeBytes = 2_000_000L,
            width = 1080,
            height = 1920,
            rotationDegrees = 0,
            totalBitrateBps = 3_200_000L,
            audioBitrateBps = 128_000L,
            fps = 30,
            videoMime = "video/avc",
            hasAudio = true
        )
        BackgroundProcessingManager.startCompressJob(app, source, CompressConfig())

        val intent = Intent(app, MediaProcessingService::class.java).apply {
            action = MediaProcessingService.ACTION_START_COMPRESS
        }
        val controller = Robolectric.buildService(MediaProcessingService::class.java, intent)
        controller.create()
        controller.startCommand(0, 1)
        controller.destroy()
    }
}
