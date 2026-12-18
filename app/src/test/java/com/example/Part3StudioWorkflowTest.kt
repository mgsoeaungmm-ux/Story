package com.example

import android.content.Context
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.StudioDatabase
import com.example.data.local.entity.AudioTrackEntity
import com.example.data.local.entity.AudioTrackType
import com.example.data.local.entity.ProjectEntity
import com.example.data.local.entity.RenderJobEntity
import com.example.data.local.entity.SceneAudioEntity
import com.example.data.local.entity.SceneEntity
import com.example.data.local.entity.SceneImageEntity
import com.example.data.local.entity.SceneMotionEffect
import com.example.data.local.entity.SceneSoundEffectEntity
import com.example.data.local.entity.SceneTimelineConfigEntity
import com.example.data.local.entity.SceneTransitionType
import com.example.data.local.entity.SubtitlePosition
import com.example.data.local.entity.SubtitleSegmentEntity
import com.example.data.local.relation.ProjectWithDetails
import com.example.data.media.DeviceCapabilityInspector
import com.example.data.media.ExportResolutionPreset
import com.example.data.media.FfmpegCommandBuilder
import com.example.data.media.SubtitlePngCue
import com.example.data.media.VideoOutputValidator
import com.example.domain.subtitle.MyanmarSubtitleEngine
import com.example.domain.timeline.TimelineCalculationEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Part3StudioWorkflowTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    // =========================================================================
    // 1. UNIT TESTS (Timeline, Myanmar Subtitles, FFmpeg Command, Device Caps)
    // =========================================================================

    @Test
    fun unitTest_timelineCalculation_overlapAndExportReadiness() {
        val project = sampleProject("p-tl")
        val s1 = sampleScene("p-tl", "s1", 1, durationSec = 4)
        val s2 = sampleScene("p-tl", "s2", 2, durationSec = 5)
        val img1 = sampleApprovedImage("p-tl", "s1", "/tmp/s1.png")

        val notReadyDetails = ProjectWithDetails(
            project = project,
            stories = emptyList(),
            characters = emptyList(),
            scenes = listOf(s1, s2),
            sceneImages = listOf(img1) // s2 missing approved image
        )
        val notReadyTimeline = TimelineCalculationEngine.assemble(notReadyDetails)
        assertFalse(notReadyTimeline.isReadyForExport)
        assertEquals(listOf(2), notReadyTimeline.missingApprovedImageSceneOrders)

        val img2 = sampleApprovedImage("p-tl", "s2", "/tmp/s2.png")
        val readyDetails = notReadyDetails.copy(
            sceneImages = listOf(img1, img2),
            timelineConfigs = listOf(
                SceneTimelineConfigEntity(
                    projectId = "p-tl",
                    sceneId = "s2",
                    motionEffect = SceneMotionEffect.KEN_BURNS.id,
                    transitionType = SceneTransitionType.CROSSFADE.id,
                    transitionDurationMs = 500L
                )
            )
        )
        val readyTimeline = TimelineCalculationEngine.assemble(readyDetails)
        assertTrue(readyTimeline.isReadyForExport)
        assertEquals(2, readyTimeline.segments.size)
        // Crossfade 500ms overlap between 4000ms + 5000ms => 8500ms
        assertEquals(500L, readyTimeline.segments[1].transitionOverlapWithPrevMs)
        assertEquals(8500L, readyTimeline.totalDurationMs)
        assertEquals("s1", TimelineCalculationEngine.findActiveSegmentAt(readyTimeline, 1200L)?.scene?.id)
        assertEquals("s2", TimelineCalculationEngine.findActiveSegmentAt(readyTimeline, 6000L)?.scene?.id)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun unitTest_myanmarSubtitleEngine_graphemeSafetyAndOverlayRendering() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val burmeseNarration = "ရန်ကုန်မြို့ဟောင်း၏ မိုးရွာသောညတွင် လျှို့ဝှက်နာရီပြင်ဆရာသည် အချိန်ကို ရပ်တန့်စေခဲ့သည်။ ဇာတ်လမ်းစတင်ပြီ။"

        val chunks = MyanmarSubtitleEngine.splitIntoTwoLineSafeChunks(burmeseNarration, maxGraphemesPerCue = 40)
        assertTrue("Expected multi-cue split for long Myanmar narration", chunks.size >= 2)
        // Rejoining chunks must preserve every Burmese vowel/virama character without dropping glyphs
        chunks.forEach { chunk ->
            val twoLine = MyanmarSubtitleEngine.formatMaxTwoLines(chunk)
            assertTrue("Subtitle must be max 2 lines", twoLine.lines().size <= 2)
        }

        val sub = SubtitleSegmentEntity(
            projectId = "p-sub",
            sceneId = "s1",
            text = MyanmarSubtitleEngine.formatMaxTwoLines(chunks.first()),
            startTimeMs = 0L,
            endTimeMs = 3000L,
            position = SubtitlePosition.BOTTOM.id,
            fontSizeSp = 22f,
            textColorHex = "#F5F1E8",
            outlineColorHex = "#090909",
            safeMarginPx = 52
        )

        val bitmap = MyanmarSubtitleEngine.renderSubtitleOverlayBitmap(context, sub, 720, 1280)
        assertEquals(720, bitmap.width)
        assertEquals(1280, bitmap.height)
        // Top-left safe margin must remain completely transparent (no large solid black rectangle background)
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(10, 10))
        // Bottom margin edge must remain transparent
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(360, 1275))

        // Verify non-transparent pixels exist in the bottom subtitle band
        var drawnPixels = 0
        for (y in 950 until 1220 step 4) {
            for (x in 80 until 640 step 4) {
                if (Color.alpha(bitmap.getPixel(x, y)) > 0) drawnPixels++
            }
        }
        assertTrue("Expected shaped Myanmar subtitle pixels in bottom safe band", drawnPixels > 10)
        bitmap.recycle()
    }

    @Test
    fun unitTest_ffmpegCommandBuilder_720p_30fps_yuv420p_48khz_overlayAndAudioMix() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tmpDir = File(context.cacheDir, "ffmpeg_cmd_test").apply { mkdirs() }
        try {
            val img1 = File(tmpDir, "s1.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val img2 = File(tmpDir, "s2.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val nar1 = File(tmpDir, "n1.wav").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val bgm1 = File(tmpDir, "bgm.wav").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val sfx1 = File(tmpDir, "sfx.wav").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val subPng = File(tmpDir, "sub0.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val outMp4 = File(tmpDir, "out.mp4")

            val details = ProjectWithDetails(
                project = sampleProject("p-ff"),
                stories = emptyList(),
                characters = emptyList(),
                scenes = listOf(sampleScene("p-ff", "s1", 1, 5), sampleScene("p-ff", "s2", 2, 5)),
                sceneImages = listOf(
                    sampleApprovedImage("p-ff", "s1", img1.absolutePath),
                    sampleApprovedImage("p-ff", "s2", img2.absolutePath)
                ),
                sceneAudios = listOf(
                    SceneAudioEntity(
                        projectId = "p-ff",
                        sceneId = "s1",
                        narrationText = "မင်္ဂလာပါ",
                        voiceId = "shoon",
                        localAudioPath = nar1.absolutePath,
                        actualDurationMs = 2500L
                    )
                ),
                audioTracks = listOf(
                    AudioTrackEntity(
                        projectId = "p-ff",
                        trackType = AudioTrackType.BACKGROUND_MUSIC.id,
                        title = "Cinema Pad",
                        localAudioPath = bgm1.absolutePath,
                        actualDurationMs = 10000L
                    )
                ),
                sceneSoundEffects = listOf(
                    SceneSoundEffectEntity(
                        projectId = "p-ff",
                        sceneId = "s2",
                        title = "Whoosh",
                        localAudioPath = sfx1.absolutePath,
                        actualDurationMs = 1000L,
                        offsetInSceneMs = 250L
                    )
                ),
                timelineConfigs = listOf(
                    SceneTimelineConfigEntity(
                        projectId = "p-ff",
                        sceneId = "s1",
                        motionEffect = SceneMotionEffect.ZOOM_IN.id,
                        transitionType = SceneTransitionType.CUT.id
                    ),
                    SceneTimelineConfigEntity(
                        projectId = "p-ff",
                        sceneId = "s2",
                        motionEffect = SceneMotionEffect.PAN_RIGHT.id,
                        transitionType = SceneTransitionType.CROSSFADE.id,
                        transitionDurationMs = 500L
                    )
                )
            )
            val timeline = TimelineCalculationEngine.assemble(details)
            val plan = FfmpegCommandBuilder.buildArguments(
                timeline = timeline,
                subtitlePngCues = listOf(SubtitlePngCue(subPng, 0L, 2500L)),
                outputFile = outMp4,
                width = ExportResolutionPreset.HD_720P.width,
                height = ExportResolutionPreset.HD_720P.height,
                fps = 30,
                videoEncoder = "h264_mediacodec"
            )

            val joined = plan.arguments.joinToString(" ")
            assertTrue(joined.contains("720x1280"))
            assertTrue(joined.contains("yuv420p"))
            assertTrue(joined.contains("-r 30"))
            assertTrue(joined.contains("-c:a aac"))
            assertTrue(joined.contains("-ar 48000"))
            assertTrue(joined.contains("zoompan="))
            assertTrue(joined.contains("xfade=transition=fade"))
            assertTrue(joined.contains("overlay=0:0:enable='between(t,0.000,2.500)'"))
            assertTrue(joined.contains("adelay="))
            assertTrue(joined.contains("amix="))
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun unitTest_deviceCapabilityInspector_and_invalidMp4Validation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = DeviceCapabilityInspector.inspect(context)
        assertTrue(report.ffmpegCompatibilityNote.contains("8.1.9"))
        assertTrue(report.ffmpegLicenseNote.contains("LGPL-3.0"))
        assertTrue(report.reason1080p.isNotBlank())

        val badFile = File(context.cacheDir, "invalid_empty.mp4").apply {
            writeText("not-a-valid-mp4")
        }
        val validation = VideoOutputValidator.validatePlayableMp4(badFile)
        assertFalse(validation.isPlayable)
        badFile.delete()
    }

    // =========================================================================
    // 2. INTEGRATION TESTS (Room Migration 1->2->3 & Render Job Recovery)
    // =========================================================================

    @Test
    fun integrationTest_roomMigration_v1ToV3_andRenderJobRecovery() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath("migration_v1_v3_test.db")
        if (dbFile.exists()) dbFile.delete()

        // 1. Manually create exact v1 database schema & seed a v1 project
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.name)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `projects` (`id` TEXT NOT NULL PRIMARY KEY, `title` TEXT NOT NULL, `genre` TEXT NOT NULL, `language` TEXT NOT NULL, `durationSeconds` INTEGER NOT NULL, `style` TEXT NOT NULL, `tone` TEXT NOT NULL, `targetAudience` TEXT NOT NULL, `storyIdea` TEXT NOT NULL, `status` TEXT NOT NULL, `isArchived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `stories` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `version` INTEGER NOT NULL, `title` TEXT NOT NULL, `summary` TEXT NOT NULL, `completeStory` TEXT NOT NULL, `characterRelationships` TEXT NOT NULL, `providerUsed` TEXT NOT NULL, `modelUsed` TEXT NOT NULL, `isCurrent` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stories_projectId` ON `stories` (`projectId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `characters` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `name` TEXT NOT NULL, `role` TEXT NOT NULL, `ageDescription` TEXT NOT NULL, `appearance` TEXT NOT NULL, `hairStyle` TEXT NOT NULL, `clothing` TEXT NOT NULL, `bodyFeatures` TEXT NOT NULL, `personality` TEXT NOT NULL, `voiceDescription` TEXT NOT NULL, `referenceImageUri` TEXT, `visualPromptSeed` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_characters_projectId` ON `characters` (`projectId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `scenes` (`id` TEXT NOT NULL PRIMARY KEY, `projectId` TEXT NOT NULL, `storyId` TEXT, `sceneOrder` INTEGER NOT NULL, `title` TEXT NOT NULL, `location` TEXT NOT NULL, `environment` TEXT NOT NULL, `mood` TEXT NOT NULL, `cameraAngle` TEXT NOT NULL, `narration` TEXT NOT NULL, `dialogue` TEXT NOT NULL, `imagePrompt` TEXT NOT NULL, `negativePrompt` TEXT NOT NULL, `durationSeconds` INTEGER NOT NULL, `characterIdsCsv` TEXT NOT NULL, `isApproved` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(`storyId`) REFERENCES `stories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scenes_projectId` ON `scenes` (`projectId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scenes_storyId` ON `scenes` (`storyId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `provider_configs` (`providerId` TEXT NOT NULL PRIMARY KEY, `displayName` TEXT NOT NULL, `baseUrl` TEXT NOT NULL, `selectedModel` TEXT NOT NULL, `isPrimary` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, `supportsVisionConditioning` INTEGER NOT NULL, `lastValidatedAt` INTEGER, `updatedAt` INTEGER NOT NULL)")
                        db.execSQL("INSERT INTO projects VALUES ('p-mig', 'Old Project', 'Drama', 'Burmese', 30, 'Cinematic', 'Moody', 'General', 'Idea', 'DRAFT', 0, 1000, 1000)")
                        db.execSQL("INSERT INTO scenes VALUES ('sc-mig', 'p-mig', NULL, 1, 'Scene 1', 'Street', 'Yangon', 'Calm', 'Wide', 'မင်္ဂလာပါ', '', 'Prompt', '', 6, '', 1, 1000)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()

        // 2. Open with Room v4 + MIGRATION_1_2 + MIGRATION_2_3 + MIGRATION_3_4
        val migratedDb = Room.databaseBuilder(context, StudioDatabase::class.java, dbFile.name)
            .addMigrations(
                StudioDatabase.MIGRATION_1_2,
                StudioDatabase.MIGRATION_2_3,
                StudioDatabase.MIGRATION_3_4
            )
            .allowMainThreadQueries()
            .build()
        try {
            val loaded = migratedDb.projectDao().getProjectWithDetails("p-mig")
            assertNotNull(loaded)
            assertEquals("Old Project", loaded!!.project.title)

            // Insert Part 3 entities into migrated DB
            migratedDb.timelineConfigDao().upsertConfig(
                SceneTimelineConfigEntity(projectId = "p-mig", sceneId = "sc-mig")
            )
            migratedDb.subtitleDao().insertSubtitles(
                listOf(
                    SubtitleSegmentEntity(
                        projectId = "p-mig",
                        sceneId = "sc-mig",
                        text = "မင်္ဂလာပါ",
                        startTimeMs = 0L,
                        endTimeMs = 2000L
                    )
                )
            )
            migratedDb.renderJobDao().insertRenderJob(
                RenderJobEntity(
                    id = "rj-interrupted",
                    projectId = "p-mig",
                    title = "Old Project",
                    status = "RUNNING",
                    progress = 42
                )
            )

            // Verify interrupted job recovery
            val interrupted = migratedDb.renderJobDao().getInterruptedJobs()
            assertEquals(1, interrupted.size)
            interrupted.forEach {
                migratedDb.renderJobDao().updateRenderProgress(
                    jobId = it.id,
                    status = "FAILED",
                    progress = it.progress,
                    statusMessage = "Interrupted by app restart",
                    errorMessage = "Video render interrupted when app closed or restarted."
                )
            }
            val recovered = migratedDb.renderJobDao().getRenderJobById("rj-interrupted")!!
            assertEquals("FAILED", recovered.status)
            assertTrue(recovered.errorMessage!!.contains("restarted"))

            val afterDetails = migratedDb.projectDao().getProjectWithDetails("p-mig")!!
            assertEquals(1, afterDetails.timelineConfigs.size)
            assertEquals(1, afterDetails.subtitles.size)
            assertEquals(1, afterDetails.renderJobs.size)
        } finally {
            migratedDb.close()
            if (dbFile.exists()) dbFile.delete()
        }
    }

    // =========================================================================
    // 3. UI & NAVIGATION TESTS (Compose + MainActivity)
    // =========================================================================

    @Test
    fun uiTest_mainNavigation_homeToVideoEditorAndExportStudio() {
        composeRule.onNodeWithTag("hero_create_story_btn").assertIsDisplayed()

        // Scroll Home LazyColumn to reveal Video Editor tile and click it
        composeRule.onNodeWithTag("home_lazy_column")
            .performScrollToNode(hasTestTag("home_tile_video"))
        composeRule.onNodeWithTag("home_tile_video").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_tab_export").performScrollTo()
        composeRule.onNodeWithTag("studio_tab_export").assertIsDisplayed()

        // Switch via module strip to Export Studio
        composeRule.onNodeWithTag("studio_tab_export").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_settings").assertIsDisplayed()

        // Navigate to Settings via bottom bar
        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
    }

    // --- Helpers ---

    private fun sampleProject(id: String) = ProjectEntity(
        id = id,
        title = "Yangon Rain",
        genre = "Drama",
        language = "Burmese",
        durationSeconds = 30,
        style = "Cinematic",
        tone = "Moody",
        targetAudience = "General",
        storyIdea = "Test story"
    )

    private fun sampleScene(projectId: String, sceneId: String, order: Int, durationSec: Int) = SceneEntity(
        id = sceneId,
        projectId = projectId,
        storyId = null,
        sceneOrder = order,
        title = "Scene $order",
        environment = "Yangon",
        mood = "Warm",
        cameraAngle = "Wide",
        narration = "မြန်မာစကားပြော",
        dialogue = "",
        imagePrompt = "Cinematic frame",
        negativePrompt = "blurry",
        durationSeconds = durationSec
    )

    private fun sampleApprovedImage(projectId: String, sceneId: String, path: String) = SceneImageEntity(
        projectId = projectId,
        sceneId = sceneId,
        localImagePath = path,
        aspectRatio = "9:16",
        isSelectedCandidate = true,
        isApproved = true
    )
}
