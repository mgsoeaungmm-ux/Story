package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.entity.CharacterEntity
import com.example.data.local.entity.CharacterImageEntity
import com.example.data.local.entity.CharacterReferenceType
import com.example.data.local.entity.ProviderConfigEntity
import com.example.data.local.relation.ProjectWithDetails
import com.example.data.security.ImageProviderSettings
import com.example.domain.model.AiProviderType
import com.example.domain.model.ImageAspectRatio
import com.example.domain.prompt.CharacterConsistencyPromptBuilder
import com.example.ui.components.ProjectPickerBanner
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioModuleStrip
import com.example.ui.components.StudioOutlinedGoldButton
import com.example.ui.components.StudioStatusPill
import com.example.ui.components.StudioTopHeader
import com.example.ui.navigation.StudioModuleTab
import com.example.ui.strings.StudioStrings
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioWarning
import java.io.File
import java.util.UUID

@Composable
fun CharacterStudioScreen(
    strings: StudioStrings,
    projectDetails: ProjectWithDetails?,
    allProjects: List<ProjectWithDetails>,
    providerConfigs: List<ProviderConfigEntity>,
    imageProviderSettings: ImageProviderSettings,
    isAiTaskRunning: Boolean = false,
    onSelectProject: (String) -> Unit,
    onCreateStory: () -> Unit,
    onNavigateModule: (StudioModuleTab) -> Unit,
    onSaveCharacter: (CharacterEntity) -> Unit,
    onCreateCharacterWithAi: (String, String) -> Unit = { _, _ -> },
    onDeleteCharacter: (String) -> Unit,
    onGenerateCharacterReference: (String, CharacterEntity, CharacterReferenceType, String, ImageAspectRatio) -> Unit,
    onUploadCharacterReference: (String, String, CharacterReferenceType, Uri) -> Unit,
    onSetPrimaryCharacterImage: (String, CharacterImageEntity) -> Unit,
    onDeleteCharacterImage: (String) -> Unit,
    onBack: () -> Unit
) {
    var editingCharacter by remember { mutableStateOf<CharacterEntity?>(null) }
    var showAiCharDialog by remember { mutableStateOf(false) }
    var uploadTarget by remember { mutableStateOf<Pair<CharacterEntity, CharacterReferenceType>?>(null) }
    var previewImage by remember { mutableStateOf<CharacterImageEntity?>(null) }

    val primaryConfig = providerConfigs.firstOrNull { it.isPrimary } ?: providerConfigs.firstOrNull()
    val activeProviderType = primaryConfig?.let { AiProviderType.fromId(it.providerId) } ?: AiProviderType.GROQ

    val referencePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val target = uploadTarget
        if (uri != null && target != null && projectDetails != null) {
            onUploadCharacterReference(projectDetails.project.id, target.first.id, target.second, uri)
        }
        uploadTarget = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            StudioTopHeader(
                title = projectDetails?.project?.title ?: strings.screenCharacterStudio,
                subtitle = strings.characterBibleTitle,
                onBack = onBack
            )

            StudioModuleStrip(
                currentTab = StudioModuleTab.CHARACTER,
                strings = strings,
                onSelectModule = onNavigateModule
            )

            if (projectDetails == null) {
                ProjectPickerBanner(
                    projects = allProjects,
                    strings = strings,
                    onSelectProject = onSelectProject,
                    onCreateNew = onCreateStory
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StudioStatusPill(
                                        text = imageProviderSettings.activeProvider.displayName,
                                        tint = if (imageProviderSettings.activeProvider.supportsReferenceConditioning) {
                                            StudioSuccess
                                        } else StudioWarning
                                    )
                                    Text(
                                        text = strings.promptBuilderTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(
                                    text = if (activeProviderType.supportsImageConditioning) {
                                        strings.conditioningSupportedMsg
                                    } else {
                                        strings.textOnlyConsistencyWarning
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudioOutlinedGoldButton(
                                text = strings.addCharacter,
                                icon = Icons.Filled.Add,
                                onClick = {
                                    editingCharacter = CharacterEntity(
                                        id = UUID.randomUUID().toString(),
                                        projectId = projectDetails.project.id,
                                        name = "",
                                        role = "",
                                        ageDescription = "",
                                        appearance = "",
                                        hairStyle = "",
                                        clothing = "",
                                        bodyFeatures = "",
                                        personality = "",
                                        voiceDescription = ""
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_character_btn")
                            )
                            StudioOutlinedGoldButton(
                                text = if (isAiTaskRunning) "Creating..." else strings.createCharacterAiBtn,
                                enabled = !isAiTaskRunning,
                                icon = Icons.Filled.AutoAwesome,
                                onClick = { showAiCharDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_create_character_btn")
                            )
                        }
                    }

                    items(projectDetails.characters, key = { it.id }) { character ->
                        val refImages = projectDetails.imagesForCharacter(character.id)
                        CharacterBibleCard(
                            character = character,
                            referenceImages = refImages,
                            strings = strings,
                            onEdit = { editingCharacter = character },
                            onDelete = { onDeleteCharacter(character.id) },
                            onGenerateRef = { refType ->
                                onGenerateCharacterReference(
                                    projectDetails.project.id,
                                    character,
                                    refType,
                                    projectDetails.project.style,
                                    ImageAspectRatio.RATIO_3_4
                                )
                            },
                            onUploadRef = { refType ->
                                uploadTarget = character to refType
                                referencePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onPreviewRef = { previewImage = it },
                            onSetPrimaryRef = { onSetPrimaryCharacterImage(character.id, it) },
                            onDeleteRef = { onDeleteCharacterImage(it.id) }
                        )
                    }
                }
            }
        }
    }

    editingCharacter?.let { target ->
        CharacterEditorDialog(
            initial = target,
            strings = strings,
            onDismiss = { editingCharacter = null },
            onSave = { updated ->
                onSaveCharacter(updated)
                editingCharacter = null
            }
        )
    }

    if (showAiCharDialog && projectDetails != null) {
        var concept by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAiCharDialog = false },
            title = { Text(strings.createCharacterAiBtn) },
            text = {
                OutlinedTextField(
                    value = concept,
                    onValueChange = { concept = it },
                    label = { Text("Character Concept (e.g., Mysterious Yangon antiquarian, mentor)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = concept.isNotBlank(),
                    onClick = {
                        onCreateCharacterWithAi(projectDetails.project.id, concept)
                        showAiCharDialog = false
                    }
                ) {
                    Text(strings.createCharacterAiBtn, color = StudioGold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAiCharDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    previewImage?.let { img ->
        AlertDialog(
            onDismissRequest = { previewImage = null },
            title = { Text(CharacterReferenceType.fromId(img.referenceType).labelEn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AsyncImage(
                        model = File(img.localImagePath),
                        contentDescription = img.referenceType,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.Crop
                    )
                    Text(
                        text = "Source: ${img.sourceType} (${img.providerUsed})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (img.prompt.isNotBlank()) {
                        Text(
                            text = img.prompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewImage = null }) {
                    Text("Close", color = StudioGold)
                }
            }
        )
    }
}

@Composable
private fun CharacterBibleCard(
    character: CharacterEntity,
    referenceImages: List<CharacterImageEntity>,
    strings: StudioStrings,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onGenerateRef: (CharacterReferenceType) -> Unit,
    onUploadRef: (CharacterReferenceType) -> Unit,
    onPreviewRef: (CharacterImageEntity) -> Unit,
    onSetPrimaryRef: (CharacterImageEntity) -> Unit,
    onDeleteRef: (CharacterImageEntity) -> Unit
) {
    var selectedRefType by remember { mutableStateOf(CharacterReferenceType.PORTRAIT) }
    val consistencySeed = remember(character) {
        CharacterConsistencyPromptBuilder.buildCharacterIdentityDescriptor(character)
    }

    StudioCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("character_card_${character.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val avatarModel: Any? = when {
                    referenceImages.any { it.isPrimary } ->
                        File(referenceImages.first { it.isPrimary }.localImagePath)
                    !character.referenceImageUri.isNullOrBlank() ->
                        if (character.referenceImageUri.startsWith("/")) {
                            File(character.referenceImageUri)
                        } else {
                            Uri.parse(character.referenceImageUri)
                        }
                    else -> null
                }

                if (avatarModel != null) {
                    AsyncImage(
                        model = avatarModel,
                        contentDescription = character.name,
                        modifier = Modifier
                            .size(58.dp)
                            .clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Face,
                            contentDescription = character.name,
                            tint = StudioGold,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = character.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (character.role.isNotBlank() || character.ageDescription.isNotBlank()) {
                        Text(
                            text = listOf(character.role, character.ageDescription)
                                .filter { it.isNotBlank() }
                                .joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_character_${character.id}")
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = strings.editCharacter, tint = StudioGold)
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_character_${character.id}")
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = strings.delete, tint = StudioError)
                }
            }

            CharacterDetailLine(strings.charAppearance, character.appearance)
            CharacterDetailLine(strings.charHair, character.hairStyle)
            CharacterDetailLine(strings.charClothing, character.clothing)
            CharacterDetailLine(strings.charBody, character.bodyFeatures)
            CharacterDetailLine(strings.charPersonality, character.personality)
            CharacterDetailLine(strings.charVoice, character.voiceDescription)

            if (consistencySeed.isNotBlank()) {
                StudioCard(highlighted = true, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Visual Identity Seed",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioGold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = consistencySeed,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Part 2: Character Reference Studio Controls
            Text(
                text = "Character Reference Studio",
                style = MaterialTheme.typography.labelLarge,
                color = StudioGold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CharacterReferenceType.entries.forEach { refType ->
                    FilterChip(
                        selected = refType == selectedRefType,
                        onClick = { selectedRefType = refType },
                        label = { Text(refType.labelEn) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioOutlinedGoldButton(
                    text = "AI Ref",
                    icon = Icons.Filled.AutoAwesome,
                    onClick = { onGenerateRef(selectedRefType) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("gen_char_ref_${character.id}")
                )
                StudioOutlinedGoldButton(
                    text = "Upload Ref",
                    icon = Icons.Filled.Upload,
                    onClick = { onUploadRef(selectedRefType) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("upload_char_ref_${character.id}")
                )
            }

            if (referenceImages.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(referenceImages, key = { it.id }) { refImg ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (refImg.isPrimary) 1.5.dp else 0.75.dp,
                                color = if (refImg.isPrimary) StudioGold else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .width(130.dp)
                                .clickable { onPreviewRef(refImg) }
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                AsyncImage(
                                    model = File(refImg.localImagePath),
                                    contentDescription = refImg.referenceType,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(MaterialTheme.shapes.small),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = CharacterReferenceType.fromId(refImg.referenceType).labelEn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { onSetPrimaryRef(refImg) }) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Set Primary",
                                            tint = if (refImg.isPrimary) StudioSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onDeleteRef(refImg) }) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = strings.delete,
                                            tint = StudioError,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterDetailLine(label: String, value: String) {
    if (value.isNotBlank()) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CharacterEditorDialog(
    initial: CharacterEntity,
    strings: StudioStrings,
    onDismiss: () -> Unit,
    onSave: (CharacterEntity) -> Unit
) {
    val context = LocalContext.current
    var name by remember(initial.id) { mutableStateOf(initial.name) }
    var role by remember(initial.id) { mutableStateOf(initial.role) }
    var age by remember(initial.id) { mutableStateOf(initial.ageDescription) }
    var appearance by remember(initial.id) { mutableStateOf(initial.appearance) }
    var hair by remember(initial.id) { mutableStateOf(initial.hairStyle) }
    var clothing by remember(initial.id) { mutableStateOf(initial.clothing) }
    var body by remember(initial.id) { mutableStateOf(initial.bodyFeatures) }
    var personality by remember(initial.id) { mutableStateOf(initial.personality) }
    var voice by remember(initial.id) { mutableStateOf(initial.voiceDescription) }
    var refImageUri by remember(initial.id) { mutableStateOf(initial.referenceImageUri) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            refImageUri = uri.toString()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.name.isBlank()) strings.addCharacter else strings.editCharacter) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.charName) })
                OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text(strings.charRole) })
                OutlinedTextField(value = age, onValueChange = { age = it }, label = { Text(strings.charAge) })
                OutlinedTextField(value = appearance, onValueChange = { appearance = it }, label = { Text(strings.charAppearance) })
                OutlinedTextField(value = hair, onValueChange = { hair = it }, label = { Text(strings.charHair) })
                OutlinedTextField(value = clothing, onValueChange = { clothing = it }, label = { Text(strings.charClothing) })
                OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text(strings.charBody) })
                OutlinedTextField(value = personality, onValueChange = { personality = it }, label = { Text(strings.charPersonality) })
                OutlinedTextField(value = voice, onValueChange = { voice = it }, label = { Text(strings.charVoice) })

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.charRefImage,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (!refImageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = if (refImageUri!!.startsWith("/")) File(refImageUri!!) else Uri.parse(refImageUri),
                        contentDescription = strings.charRefImage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.Crop
                    )
                    TextButton(onClick = { refImageUri = null }) {
                        Text(strings.clearReferenceImage, color = StudioError)
                    }
                }
                StudioOutlinedGoldButton(
                    text = strings.pickReferenceImage,
                    icon = Icons.Filled.Image,
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            role = role.trim(),
                            ageDescription = age.trim(),
                            appearance = appearance.trim(),
                            hairStyle = hair.trim(),
                            clothing = clothing.trim(),
                            bodyFeatures = body.trim(),
                            personality = personality.trim(),
                            voiceDescription = voice.trim(),
                            referenceImageUri = refImageUri
                        )
                    )
                }
            ) {
                Text(strings.save, color = StudioGold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
