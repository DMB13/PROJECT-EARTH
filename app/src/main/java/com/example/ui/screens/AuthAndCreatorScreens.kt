package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.character.CharacterCatalog
import com.example.character.CreatorMode
import com.example.character.LightingPreset
import com.example.core.AppLanguage
import com.example.core.Strings
import com.example.data.onGoogleSignInClicked
import com.example.geo.KayangaDataset
import com.example.ui.components.CharacterAvatarCanvas
import com.example.viewmodel.CharacterDraftState

@Composable
fun AuthScreen(
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF071018), Color(0xFF102432), Color(0xFF0B1218))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Wireframe globe hero illustration
            Canvas(modifier = Modifier.size(148.dp)) {
                val r = size.minDimension * 0.44f
                val c = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFF1B5570), Color(0xFF0B2230)),
                        center = c,
                        radius = r
                    ),
                    radius = r,
                    center = c
                )
                drawCircle(Color(0xFF38BDF8), radius = r, center = c, style = Stroke(2.5f))
                drawLine(Color(0x6638BDF8), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1.5f)
                drawLine(Color(0x6638BDF8), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1.5f)
                drawCircle(Color(0xFFE87A3D), radius = 8f, center = Offset(c.x + r * 0.18f, c.y + r * 0.08f))
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = Strings.get(language, "app_title"),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = Strings.get(language, "subtitle_kayanga"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.tertiary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "WGS84 -1.5236°, 31.1408° • 1,624m • z15 Offline Pack",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilterChip(
                    selected = language == AppLanguage.EN,
                    onClick = { onLanguageChange(AppLanguage.EN) },
                    label = { Text("English") },
                    leadingIcon = { Icon(Icons.Filled.Language, contentDescription = null) },
                    modifier = Modifier.testTag("auth_lang_en")
                )
                FilterChip(
                    selected = language == AppLanguage.SW,
                    onClick = { onLanguageChange(AppLanguage.SW) },
                    label = { Text("Kiswahili") },
                    leadingIcon = { Icon(Icons.Filled.Language, contentDescription = null) },
                    modifier = Modifier.testTag("auth_lang_sw")
                )
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    isLoading = true
                    errorMessage = null
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            isLoading = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg ->
                            isLoading = false
                            errorMessage = msg
                        },
                        scope = scope,
                        onAuthCancelled = {
                            isLoading = false
                        }
                    )
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("google_sign_in_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.2.dp
                    )
                } else {
                    Icon(Icons.Filled.Public, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(Strings.get(language, "sign_in_google"))
                }
            }

            if (errorMessage != null) {
                Spacer(Modifier.height(12.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.15f))
                ) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CharacterCreatorScreen(
    draft: CharacterDraftState,
    language: AppLanguage,
    canCancel: Boolean,
    onCancel: () -> Unit,
    onStepChange: (Int) -> Unit,
    onModeChange: (CreatorMode) -> Unit,
    onAppearanceUpdate: (com.example.character.CharacterAppearance) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRandomize: () -> Unit,
    onApplyPreset: (String) -> Unit,
    onApplyGuided: (String, String, Int) -> Unit,
    onProfileUpdate: (com.example.character.CharacterProfile) -> Unit,
    onPreviewControl: (Float?, Boolean?, LightingPreset?) -> Unit,
    onStartLocationSelected: (String, com.example.geo.GeodeticCoord) -> Unit,
    onConfirmEnterWorld: () -> Unit
) {
    BackHandler(enabled = draft.stepIndex > 0 || canCancel) {
        if (draft.stepIndex > 0) onStepChange(draft.stepIndex - 1) else onCancel()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Strings.get(language, "creator_title"),
                style = MaterialTheme.typography.headlineMedium
            )
            if (canCancel) {
                TextButton(onClick = onCancel, modifier = Modifier.testTag("creator_cancel_btn")) {
                    Text("Back to World")
                }
            }
        }

        // Step indicator chips (Appearance -> Profile -> Confirm -> Starting Location)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                0 to Strings.get(language, "step_appearance"),
                1 to Strings.get(language, "step_profile"),
                2 to Strings.get(language, "step_confirm"),
                3 to Strings.get(language, "step_location")
            ).forEach { (idx, label) ->
                FilterChip(
                    selected = draft.stepIndex == idx,
                    onClick = { onStepChange(idx) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("creator_step_$idx")
                )
            }
        }

        // Neutral capability notice (Hard Rule A4, 2.2.5)
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = Strings.get(language, "neutral_stats_note"),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp)
            )
        }

        when (draft.stepIndex) {
            0 -> {
                // Live 360-degree Preview
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CharacterAvatarCanvas(
                            appearance = draft.appearance,
                            yawDeg = draft.previewYawDeg,
                            closeUpFace = draft.closeUpFace,
                            lighting = draft.lighting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row {
                                IconButton(onClick = { onPreviewControl(-45f, null, null) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "Rotate Left")
                                }
                                IconButton(onClick = { onPreviewControl(45f, null, null) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate Right")
                                }
                                FilterChip(
                                    selected = draft.closeUpFace,
                                    onClick = { onPreviewControl(null, !draft.closeUpFace, null) },
                                    label = { Text(if (draft.closeUpFace) "Face" else "Full Body") },
                                    leadingIcon = { Icon(Icons.Filled.Face, contentDescription = null) }
                                )
                            }
                            Row {
                                IconButton(onClick = onUndo, enabled = draft.undoStack.isNotEmpty()) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                                }
                                IconButton(onClick = onRedo, enabled = draft.redoStack.isNotEmpty()) {
                                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                                }
                                IconButton(onClick = onRandomize, modifier = Modifier.testTag("randomize_appearance_btn")) {
                                    Icon(Icons.Filled.Casino, contentDescription = "Randomize")
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LightingPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = draft.lighting == preset,
                                    onClick = { onPreviewControl(null, null, preset) },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                    }
                }

                // Creator Mode Switcher (Modes A, B, C)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = draft.mode == CreatorMode.CUSTOM,
                        onClick = { onModeChange(CreatorMode.CUSTOM) },
                        label = { Text(Strings.get(language, "mode_custom")) }
                    )
                    FilterChip(
                        selected = draft.mode == CreatorMode.PREDEFINED,
                        onClick = { onModeChange(CreatorMode.PREDEFINED) },
                        label = { Text(Strings.get(language, "mode_preset")) }
                    )
                    FilterChip(
                        selected = draft.mode == CreatorMode.GUIDED,
                        onClick = { onModeChange(CreatorMode.GUIDED) },
                        label = { Text(Strings.get(language, "mode_guided")) }
                    )
                }

                when (draft.mode) {
                    CreatorMode.PREDEFINED -> {
                        CharacterCatalog.presets.forEach { preset ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onApplyPreset(preset.id) }
                                    .testTag("preset_${preset.id}")
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(preset.title, style = MaterialTheme.typography.titleMedium)
                                    Text(preset.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    CreatorMode.GUIDED -> {
                        var climatePref by remember { mutableStateOf("Warm Highlands") }
                        var stylePref by remember { mutableStateOf("Traditional") }
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Guided Questionnaire (Deterministic -> Editable)", style = MaterialTheme.typography.titleMedium)
                                Text("Preferred Climate Comfort:")
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("Warm Highlands", "Breezy", "Cool Shade").forEach { c ->
                                        FilterChip(selected = climatePref == c, onClick = { climatePref = c }, label = { Text(c) })
                                    }
                                }
                                Text("Wardrobe Style:")
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("Traditional", "Professional", "Outdoor", "Casual").forEach { s ->
                                        FilterChip(selected = stylePref == s, onClick = { stylePref = s }, label = { Text(s) })
                                    }
                                }
                                Button(onClick = { onApplyGuided(climatePref, stylePref, draft.appearance.skinToneIndex) }) {
                                    Text("Generate Guided Appearance")
                                }
                            }
                        }
                    }
                    CreatorMode.CUSTOM -> {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Skin Tone Spectrum", style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CharacterCatalog.skinTonePalette.forEachIndexed { idx, hex ->
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color(hex))
                                                .border(
                                                    width = if (draft.appearance.skinToneIndex == idx) 3.dp else 1.dp,
                                                    color = if (draft.appearance.skinToneIndex == idx) MaterialTheme.colorScheme.primary else Color.Gray,
                                                    shape = CircleShape
                                                )
                                                .clickable { onAppearanceUpdate(draft.appearance.copy(skinToneIndex = idx)) }
                                        )
                                    }
                                }

                                Text("Hair Style", style = MaterialTheme.typography.titleMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CharacterCatalog.hairStyles.forEach { hair ->
                                        FilterChip(
                                            selected = draft.appearance.hairStyle == hair,
                                            onClick = { onAppearanceUpdate(draft.appearance.copy(hairStyle = hair)) },
                                            label = { Text(hair) }
                                        )
                                    }
                                }

                                Text("Clothing & Cultural Attire", style = MaterialTheme.typography.titleMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CharacterCatalog.clothingStyles.forEach { cloth ->
                                        FilterChip(
                                            selected = draft.appearance.clothingStyle == cloth,
                                            onClick = { onAppearanceUpdate(draft.appearance.copy(clothingStyle = cloth)) },
                                            label = { Text(cloth) }
                                        )
                                    }
                                }

                                Text("Height: ${draft.appearance.heightCm} cm", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = draft.appearance.heightCm.toFloat(),
                                    onValueChange = { onAppearanceUpdate(draft.appearance.copy(heightCm = it.toInt())) },
                                    valueRange = 148f..202f
                                )

                                Text("Build & Accessories", style = MaterialTheme.typography.titleMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CharacterCatalog.builds.forEach { b ->
                                        FilterChip(
                                            selected = draft.appearance.build == b,
                                            onClick = { onAppearanceUpdate(draft.appearance.copy(build = b)) },
                                            label = { Text(b) }
                                        )
                                    }
                                    CharacterCatalog.accessories.forEach { acc ->
                                        FilterChip(
                                            selected = draft.appearance.accessory == acc,
                                            onClick = { onAppearanceUpdate(draft.appearance.copy(accessory = acc)) },
                                            label = { Text(acc) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // Step 2: Profile Schema v1 (Independent Birthplace, Nationality, Fictional Identity Only)
                val p = draft.profile
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Fictional Civil & Personal Identity (No Real IDs)", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = p.firstName,
                            onValueChange = { onProfileUpdate(p.copy(firstName = it)) },
                            label = { Text("First Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("profile_first_name")
                        )
                        OutlinedTextField(
                            value = p.surname,
                            onValueChange = { onProfileUpdate(p.copy(surname = it)) },
                            label = { Text("Surname") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("profile_surname")
                        )
                        Text("Gender Identity")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Female", "Male", "Non-binary").forEach { g ->
                                FilterChip(selected = p.gender == g, onClick = { onProfileUpdate(p.copy(gender = g)) }, label = { Text(g) })
                            }
                        }
                        Text("Birth Year: ${p.birthYear} (World Age: ${p.computedAge()})")
                        Slider(
                            value = p.birthYear.toFloat(),
                            onValueChange = { onProfileUpdate(p.copy(birthYear = it.toInt())) },
                            valueRange = 1950f..2008f
                        )
                        OutlinedTextField(
                            value = p.nationality,
                            onValueChange = { onProfileUpdate(p.copy(nationality = it)) },
                            label = { Text("Nationality (Independent from Starting Location)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = p.birthplace,
                            onValueChange = { onProfileUpdate(p.copy(birthplace = it)) },
                            label = { Text("Birthplace (Independent from Starting Location)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = p.occupation,
                            onValueChange = { onProfileUpdate(p.copy(occupation = it)) },
                            label = { Text("Initial Occupation / Direction") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = p.civilStatus,
                            onValueChange = { onProfileUpdate(p.copy(civilStatus = it)) },
                            label = { Text("Civil Status") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("profile_civil_status")
                        )
                        OutlinedTextField(
                            value = p.experienceSummary,
                            onValueChange = { onProfileUpdate(p.copy(experienceSummary = it)) },
                            label = { Text("Experience & Background Summary") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("profile_experience")
                        )
                        Text("Primary Language")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = p.primaryLanguage == lang,
                                    onClick = { onProfileUpdate(p.copy(primaryLanguage = lang)) },
                                    label = { Text(lang.displayName) }
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
                // Step 3: Confirmation
                val p = draft.profile
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Confirm Character Identity", style = MaterialTheme.typography.titleLarge)
                        Text("${p.firstName} ${p.surname} • Age ${p.computedAge()} • ${p.gender} • ${p.civilStatus}")
                        Text("Sim ID: ${p.simIdCode} (${p.legalIdentityStatus})", style = MaterialTheme.typography.labelMedium)
                        Text("Nationality: ${p.nationality} • Birthplace: ${p.birthplace}")
                        Text("Occupation: ${p.occupation} (${p.experienceSummary}) • Language: ${p.primaryLanguage.displayName}")
                        Text("Appearance: ${draft.appearance.hairStyle}, ${draft.appearance.clothingStyle}, ${draft.appearance.heightCm}cm")
                        Text(
                            text = Strings.get(language, "no_compulsory_mission"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }

            3 -> {
                // Step 4: Starting Location Picker (Supported Coverage vs View-Only)
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Select Starting Location on Earth", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Active Simulation Region: Kayanga, Karagwe District, Kagera, Tanzania (z15 Region Pack Ready).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        KayangaDataset.gazetteerPlaces.forEach { place ->
                            val isSelected = draft.startLocationName == place.name
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = place.supportedForPlay) {
                                        onStartLocationSelected(place.name, place.coord)
                                    }
                                    .testTag("start_loc_${place.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${place.name} (${place.country})", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "%.4f°, %.4f° • %s".format(place.coord.latitude, place.coord.longitude, place.summary),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = if (place.supportedForPlay) Icons.Filled.LocationOn else Icons.Filled.Explore,
                                        contentDescription = null,
                                        tint = if (place.supportedForPlay) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (draft.stepIndex > 0) {
                OutlinedButton(
                    onClick = { onStepChange(draft.stepIndex - 1) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Back")
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }

            if (draft.stepIndex < 3) {
                Button(
                    onClick = { onStepChange(draft.stepIndex + 1) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("creator_next_btn")
                ) {
                    Text("Next")
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
            } else {
                Button(
                    onClick = onConfirmEnterWorld,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("enter_world_btn")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(Strings.get(language, "enter_kayanga"))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
