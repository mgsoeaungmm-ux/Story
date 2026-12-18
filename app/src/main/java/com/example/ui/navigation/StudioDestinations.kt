package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object ProjectsRoute

@Serializable
data class CreateStoryRoute(val projectId: String? = null)

@Serializable
data class StoryStudioRoute(val projectId: String? = null)

@Serializable
data class CharacterStudioRoute(val projectId: String? = null)

@Serializable
data class ImageStudioRoute(val projectId: String? = null)

@Serializable
data class VoiceAudioStudioRoute(val projectId: String? = null)

@Serializable
data class VideoEditorRoute(val projectId: String? = null)

@Serializable
data class ExportStudioRoute(val projectId: String? = null)

@Serializable
data object SettingsRoute

enum class StudioModuleTab {
    STORY,
    CHARACTER,
    IMAGE,
    VOICE,
    VIDEO,
    EXPORT
}
