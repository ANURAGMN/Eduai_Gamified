package com.ncert7.aitutorandlab.ui.screens.whiteboard

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.ncert7.aitutorandlab.R
import com.ncert7.aitutorandlab.data.local.SharedPreferenceUtils
import com.ncert7.aitutorandlab.data.remote.WbRevealTimelineUnit
import com.ncert7.aitutorandlab.ui.screens.chatbotscreen.components.AutoListenAfterAgentTurn
import com.ncert7.aitutorandlab.ui.screens.chatbotscreen.components.ChatHeaderIcons
import com.ncert7.aitutorandlab.ui.screens.chatbotscreen.components.dataclass.ChatBotSettingsState
import com.ncert7.aitutorandlab.ui.screens.chatbotscreen.components.text.TextProcessor
import com.ncert7.aitutorandlab.ui.screens.whiteboard.components.WhiteboardSettings
import com.ncert7.aitutorandlab.ui.screens.whiteboard.components.WhiteboardVoiceInputBar
import com.ncert7.aitutorandlab.ui.viewModel.SpeechToText
import com.ncert7.aitutorandlab.ui.viewModel.TextToSpeech
import kotlin.math.abs
import kotlin.math.roundToInt

private const val VISUAL_MIN_ZOOM = 1.0f
private const val VISUAL_MAX_ZOOM = 2.5f
private const val VISUAL_ZOOM_STEP = 0.25f

private const val FLOW_MIN_ZOOM = 1.0f
private const val FLOW_MAX_ZOOM = 1.8f
private const val FLOW_ZOOM_STEP = 0.2f

@Composable
fun CustomTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1E1E1E))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        Text(
            text = title,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhiteboardConceptsScreen(
    onBackClick: () -> Unit,
    onConceptClick: (String) -> Unit,
    viewModel: WhiteboardViewModel = hiltViewModel()
) {
    val concepts by viewModel.concepts.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    var selectedFilter by remember { mutableStateOf("All") }

    val filteredConcepts = remember(concepts, selectedFilter) {
        if (selectedFilter == "All") {
            concepts
        } else {
            concepts.filter { it.subject?.equals(selectedFilter, ignoreCase = true) == true }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.fetchConcepts()
    }

    Scaffold(
        topBar = { CustomTopBar(title = "Whiteboard Concepts", onBack = onBackClick) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize().background(Color(0xFFF4F6F9))) {
            if (errorMessage != null) {
                ErrorBanner(errorMessage!!)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All", "Science", "Math").forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter, fontSize = 12.sp) },
                        modifier = Modifier.height(32.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = Color.Black,
                            selectedContainerColor = Color(0xFF4F46E5),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            if (isLoading && concepts.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = 4.dp)) {
                    items(filteredConcepts) { concept ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .clickable { onConceptClick(concept.conceptId) },
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(concept.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.Black)
                                Spacer(modifier = Modifier.height(2.dp))

                                val displaySubject = concept.subject?.replaceFirstChar { it.uppercase() } ?: "N/A"

                                Text(
                                    "Subject: $displaySubject | Chapter: ${concept.chapter} | Visuals: ${if(concept.hasScene) "Yes" else "No"}",
                                    color = Color.DarkGray,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhiteboardChatbotScreen(
    conceptId: String,
    onBackClick: () -> Unit,
    viewModel: WhiteboardViewModel = hiltViewModel(),
    ttsController: TextToSpeech = hiltViewModel(),
    sttController: SpeechToText = hiltViewModel()
) {
    val context = LocalContext.current
    val sharedPrefs = remember { SharedPreferenceUtils(context) }
    val volumeHint = stringResource(R.string.whiteboard_volume_hint)

    val chatHistory by viewModel.chatHistory.collectAsState()
    val whiteboardData by viewModel.whiteboardData.collectAsState()
    val latestTurn by viewModel.latestTurn.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val title by viewModel.conceptTitle.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val conceptsList by viewModel.concepts.collectAsState()

    var inputText by remember { mutableStateOf("") }
    var showSettingsMenu by remember { mutableStateOf(false) }

    // Zoom levels for Visual Board and Process Flow (minimum locked to 1.0f default)
    var visualZoom by remember(whiteboardData?.svgString) { mutableStateOf(VISUAL_MIN_ZOOM) }
    var flowZoom by remember(conceptId) { mutableStateOf(FLOW_MIN_ZOOM) }

    LaunchedEffect(Unit) {
        Toast.makeText(context, volumeHint, Toast.LENGTH_LONG).show()
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.onSessionLeaving()
        }
    }

    var handsFreeMode by remember { mutableStateOf(sharedPrefs.getHandsFreeMode()) }
    var inputMode by remember { mutableStateOf(if (sharedPrefs.getVoiceFirst()) "voice" else "text") }
    var focusTextField by remember { mutableStateOf(false) }

    var settingsState by remember {
        // Always force the default size to Medium (28f) when opening a concept
        mutableStateOf(ChatBotSettingsState(messageFontSp = 28f))
    }

    val ttsState by ttsController.state.collectAsState()
    val sttState by sttController.state.collectAsState()

    val voiceOptions = remember(ttsState.availableVoices, settingsState.selectedAvatar) {
        ttsController.getFilteredVoiceOptions("en", settingsState.selectedAvatar)
    }
    val displayedVoiceName = remember(ttsState.selectedVoice, settingsState.selectedAvatar) {
        ttsState.selectedVoice?.let { ttsController.formatVoiceName(it) }
            ?: ttsController.getDefaultVoiceName("en", settingsState.selectedAvatar)
    }

    val scrollState = rememberScrollState()
    var allowAutoScroll by remember { mutableStateOf(true) }
    val isDragged by scrollState.interactionSource.collectIsDraggedAsState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    var permissionGranted by remember { mutableStateOf(false) }
    var pendingMicPermissionRequest by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        permissionGranted = isGranted
        pendingMicPermissionRequest = false
        sttController.handlePermissionResult(
            SpeechToText.RECORD_AUDIO_PERMISSION_REQUEST,
            if (isGranted) intArrayOf(PackageManager.PERMISSION_GRANTED)
            else intArrayOf(PackageManager.PERMISSION_DENIED)
        )
    }

    val beginListening: () -> Unit = {
        if (permissionGranted && sttState.isInitialized) {
            sttController.startListening("en-IN")
        } else if (!permissionGranted) {
            if (!pendingMicPermissionRequest) {
                pendingMicPermissionRequest = true
                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    LaunchedEffect(Unit) {
        permissionGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        ttsController.initialize(context)
        sttController.initialize(context)
    }

    LaunchedEffect(showSettingsMenu) {
        if (showSettingsMenu && conceptsList.isEmpty()) {
            settingsState = settingsState.copy(isLoadingConcepts = true)
            viewModel.fetchConcepts()
        }
    }

    LaunchedEffect(conceptsList, conceptId) {
        if (conceptsList.isNotEmpty()) {
            settingsState = settingsState.copy(
                availableConcepts = conceptsList.map { it.conceptId },
                displayConcepts = conceptsList.map { it.title },
                selectedConcept = conceptId,
                isLoadingConcepts = false
            )
        } else {
            settingsState = settingsState.copy(selectedConcept = conceptId)
        }
    }

    LaunchedEffect(latestTurn) {
        latestTurn?.let { turn ->
            allowAutoScroll = true
            ttsController.speak(turn.message)
        }
    }

    LaunchedEffect(focusTextField) {
        if (focusTextField) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    var wasListening by remember { mutableStateOf(false) }
    LaunchedEffect(sttState.isListening) {
        if (wasListening && !sttState.isListening) {
            val spokenText = sttState.resultText.trim()
            if (spokenText.isNotBlank()) {
                viewModel.sendMessage(spokenText)
            }
        }
        wasListening = sttState.isListening
    }

    val currentWordIndex by ttsController.currentWordIndex.collectAsState()
    val latestMessage = latestTurn?.message ?: ""
    // Before the teacher starts speaking this turn, keep reveal at char 0 so scene
    // parts / flowchart steps stay hidden. After speech finishes, show everything.
    var speechStartedForTurn by remember(latestMessage) { mutableStateOf(false) }
    LaunchedEffect(ttsState.isSpeaking, latestMessage) {
        if (ttsState.isSpeaking) speechStartedForTurn = true
    }
    val currentCharIndex = remember(
        currentWordIndex,
        ttsState.isSpeaking,
        latestMessage,
        speechStartedForTurn,
    ) {
        when {
            ttsState.isSpeaking && currentWordIndex == -1 -> 0
            ttsState.isSpeaking -> {
                val matches = Regex("\\S+").findAll(latestMessage).toList()
                if (currentWordIndex in matches.indices) {
                    matches[currentWordIndex].range.first
                } else {
                    0
                }
            }
            !speechStartedForTurn -> 0
            else -> Int.MAX_VALUE
        }
    }
    // User can skip timed reveal for this turn (resets when the tutor message changes).
    var forceRevealAll by remember(latestMessage) { mutableStateOf(false) }
    val effectiveCharIndex = if (forceRevealAll) Int.MAX_VALUE else currentCharIndex

    LaunchedEffect(isDragged) {
        if (isDragged) allowAutoScroll = false
    }

    LaunchedEffect(effectiveCharIndex) {
        if (allowAutoScroll && effectiveCharIndex < Int.MAX_VALUE && scrollState.maxValue > 0) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    LaunchedEffect(conceptId) {
        viewModel.startSession(conceptId)
    }

    Scaffold(
        topBar = {
            CustomTopBar(title = title) {
                ttsController.stop()
                onBackClick()
            }
        },
        modifier = Modifier.imePadding()
    ) { padding ->

        AutoListenAfterAgentTurn(
            enabled = inputMode == "voice" && handsFreeMode && !showSettingsMenu,
            turnComplete = !ttsState.isSpeaking && !isLoading && latestTurn != null,
            isListening = sttState.isListening,
            canListen = permissionGranted && sttState.isInitialized,
            onStartListening = {
                sttController.startListening("en-IN")
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding(), bottom = 0.dp)
                .background(Color(0xFFF4F6F9))
        ) {
            ChatHeaderIcons(
                isSpeaking = ttsState.isSpeaking,
                showSettingsMenu = showSettingsMenu,
                onVolumeClick = {
                    if (ttsState.isSpeaking) ttsController.stop()
                    else ttsController.speak(latestMessage)
                },
                onSettingsClick = { showSettingsMenu = !showSettingsMenu },
                settingsContent = {
                    WhiteboardSettings(
                        expanded = true,
                        onDismiss = { showSettingsMenu = false },
                        state = settingsState.copy(
                            voiceOptions = voiceOptions,
                            displayedVoiceName = displayedVoiceName
                        ),
                        onVoiceChange = { selectedDisplayName ->
                            ttsState.availableVoices.find { ttsController.formatVoiceName(it) == selectedDisplayName }?.let { voice ->
                                ttsController.setVoice(voice)
                                if (ttsState.isSpeaking) {
                                    ttsController.stop()
                                    ttsController.speak(latestMessage)
                                }
                            }
                        },
                        onConceptChange = { newConceptId ->
                            if (newConceptId != conceptId) {
                                viewModel.startSession(newConceptId)
                                settingsState = settingsState.copy(selectedConcept = newConceptId)
                                showSettingsMenu = false
                            }
                        },
                        onSpeedChange = { label ->
                            settingsState = settingsState.copy(selectedSpeed = label)
                            val speed = when (label) { "0.75x" -> 0.75f; "1.25x" -> 1.25f; "1.5x" -> 1.5f; else -> 1.0f }
                            ttsController.setSpeechRate(speed)
                        },
                        handsFreeMode = handsFreeMode,
                        onHandsFreeChange = {
                            handsFreeMode = it
                            sharedPrefs.setHandsFreeMode(it)
                        },
                        voiceFirst = inputMode == "voice",
                        onInputModeChange = { voiceFirst ->
                            sharedPrefs.setVoiceFirst(voiceFirst)
                            if (!voiceFirst) sttController.stopListening()
                            focusTextField = false
                            inputMode = if (voiceFirst) "voice" else "text"
                        },
                        onFontSizeChange = { sp ->
                            sharedPrefs.setChatMessageFontSp(sp)
                            settingsState = settingsState.copy(messageFontSp = sp)
                        }
                    )
                }
            )

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color.Black),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, top = 0.dp, bottom = 4.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "Visual Board",
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray,
                            modifier = Modifier.weight(1f),
                        )
                        if (!whiteboardData?.svgString.isNullOrEmpty()) {
                            if (!forceRevealAll) {
                                OutlinedButton(
                                    onClick = { forceRevealAll = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF4F46E5)),
                                ) {
                                    Text("Show all", fontSize = 12.sp)
                                }
                            }
                            ZoomControls(
                                zoom = visualZoom,
                                minZoom = VISUAL_MIN_ZOOM,
                                maxZoom = VISUAL_MAX_ZOOM,
                                step = VISUAL_ZOOM_STEP,
                                onZoomChange = { visualZoom = it },
                            )
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    when {
                        isLoading && whiteboardData == null -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Visuals loading...", color = Color.LightGray)
                            }
                        }
                        whiteboardData?.svgString.isNullOrEmpty() -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    if (isLoading) "Visuals loading..." else "No visual for this step",
                                    color = Color.LightGray,
                                )
                            }
                        }
                        else -> {
                            val timeline = latestTurn?.revealTimeline ?: emptyList()
                            SvgRenderer(
                                svgString = whiteboardData!!.svgString!!,
                                timeline = timeline,
                                currentCharIndex = effectiveCharIndex,
                                zoom = visualZoom,
                                onZoomChange = { visualZoom = it },
                            )
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Color.Black),
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Process Flow",
                            fontWeight = FontWeight.Bold,
                            color = Color.Gray,
                            modifier = Modifier.weight(1f),
                        )
                        if (whiteboardData?.explanationCard != null || !whiteboardData?.flowchartSteps.isNullOrEmpty()) {
                            ZoomControls(
                                zoom = flowZoom,
                                minZoom = FLOW_MIN_ZOOM,
                                maxZoom = FLOW_MAX_ZOOM,
                                step = FLOW_ZOOM_STEP,
                                onZoomChange = { flowZoom = it },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                allowAutoScroll = true
                                ttsController.stop()
                                ttsController.speak(latestMessage)
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF4F46E5))
                        ) { Text("Replay", fontSize = 12.sp) }

                        OutlinedButton(
                            onClick = { ttsController.stop() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF4F46E5))
                        ) { Text("Stop", fontSize = 12.sp) }
                    }

                    HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))

                    if (whiteboardData != null) {
                        val timeline = latestTurn?.revealTimeline ?: emptyList()

                        whiteboardData?.explanationCard?.let { card ->
                            val cardTimeline = timeline.find { it.unitType == "text_card" }
                            val isRevealed = cardTimeline == null || cardTimeline.triggerCharIndex <= effectiveCharIndex
                            AnimatedVisibility(visible = isRevealed, enter = fadeIn()) {
                                HandwritingExplanationSection(
                                    card = card,
                                    messageFontSp = settingsState.messageFontSp,
                                    zoomFactor = flowZoom,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }

                        whiteboardData?.flowchartSteps?.let { steps ->
                            if (steps.isNotEmpty()) {
                                FlowchartSection(
                                    steps = steps,
                                    timeline = timeline,
                                    currentCharIndex = effectiveCharIndex,
                                    messageFontSp = settingsState.messageFontSp,
                                    zoomFactor = flowZoom,
                                )
                            }
                        }
                    }
                }
            }

            Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                if (errorMessage != null) {
                    ErrorBanner(message = errorMessage!!)
                }

                val lastUserMsg = chatHistory.lastOrNull { it.role == "user" }?.content
                if (!lastUserMsg.isNullOrEmpty()) {
                    val uiScale = when (settingsState.messageFontSp) {
                        24f -> 0.8f
                        32f -> 1.2f
                        else -> 1.0f
                    }
                    Text(
                        text = "You: $lastUserMsg",
                        color = Color.DarkGray,
                        fontSize = (14 * uiScale).sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                if (isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                }

                if (inputMode == "voice") {
                    Column(modifier = Modifier.imePadding()) {
                        WhiteboardVoiceInputBar(
                            isKannada = false,
                            isListening = sttState.isListening,
                            isSpeaking = ttsState.isSpeaking,
                            isThinking = isLoading,
                            transcript = sttState.resultText,
                            statusMessage = sttState.statusMessage,
                            amplitude = sttState.audioAmplitude,
                            onMicTap = { beginListening() },
                            onStopListening = { sttController.stopListening() },
                            onSwitchToType = {
                                sttController.stopListening()
                                inputMode = "text"
                                focusTextField = true
                            },
                            messageFontSp = settingsState.messageFontSp
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().background(Color.White).padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester),
                            placeholder = { Text("Ask a question...", color = Color.DarkGray) },
                            shape = RoundedCornerShape(24.dp),
                            textStyle = LocalTextStyle.current.copy(color = Color.Black),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.Black,
                                unfocusedTextColor = Color.Black,
                                focusedContainerColor = Color.White,
                                unfocusedContainerColor = Color.White,
                                cursorColor = Color(0xFF4F46E5)
                            )
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        if (inputText.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    allowAutoScroll = true
                                    ttsController.stop()
                                    viewModel.sendMessage(inputText)
                                    inputText = ""
                                },
                                enabled = !isLoading
                            ) {
                                Icon(
                                    Icons.Default.Send,
                                    contentDescription = "Send",
                                    tint = if(!isLoading) Color(0xFF4F46E5) else Color.LightGray
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    focusTextField = false
                                    inputMode = "voice"
                                    beginListening()
                                },
                                enabled = !isLoading
                            ) {
                                Icon(
                                    Icons.Default.Mic,
                                    contentDescription = "Speak",
                                    tint = if(!isLoading) Color(0xFF4F46E5) else Color.LightGray
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------- UI COMPONENTS ----------------

@Composable
private fun ZoomControls(
    zoom: Float,
    minZoom: Float,
    maxZoom: Float,
    step: Float,
    onZoomChange: (Float) -> Unit,
) {
    val canZoomOut = zoom > minZoom + 0.01f
    val canZoomIn = zoom < maxZoom - 0.01f
    val accent = Color(0xFF4F46E5)

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (canZoomOut) Color(0xFFEEF2FF) else Color(0xFFF3F4F6))
                .border(
                    width = 1.dp,
                    color = if (canZoomOut) accent else Color(0xFFD1D5DB),
                    shape = RoundedCornerShape(6.dp),
                )
                .clickable(enabled = canZoomOut) {
                    val next = (((zoom - step) * 100f).roundToInt() / 100f).coerceIn(minZoom, maxZoom)
                    onZoomChange(next)
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "−",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (canZoomOut) accent else Color.Gray,
            )
        }

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (canZoomIn) Color(0xFFEEF2FF) else Color(0xFFF3F4F6))
                .border(
                    width = 1.dp,
                    color = if (canZoomIn) accent else Color(0xFFD1D5DB),
                    shape = RoundedCornerShape(6.dp),
                )
                .clickable(enabled = canZoomIn) {
                    val next = (((zoom + step) * 100f).roundToInt() / 100f).coerceIn(minZoom, maxZoom)
                    onZoomChange(next)
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "+",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (canZoomIn) accent else Color.Gray,
            )
        }
    }
}

private fun clampPanOffset(raw: Offset, scale: Float, containerSize: IntSize): Offset {
    if (scale <= 1f || containerSize.width == 0 || containerSize.height == 0) return Offset.Zero
    val maxX = (containerSize.width * (scale - 1f)) / 2f
    val maxY = (containerSize.height * (scale - 1f)) / 2f
    return Offset(
        x = raw.x.coerceIn(-maxX, maxX),
        y = raw.y.coerceIn(-maxY, maxY),
    )
}

@Composable
fun ErrorBanner(message: String) {
    val displayMessage = if (message.contains("{") || message.contains("500")) {
        "The tutor is taking a break. Please try again."
    } else {
        message
    }

    Row(
        modifier = Modifier.fillMaxWidth().background(Color(0xFFFFE4E6)).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.ErrorOutline, contentDescription = "Error", tint = Color(0xFFE11D48), modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = displayMessage, color = Color(0xFFE11D48), fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SvgRenderer(
    svgString: String,
    timeline: List<WbRevealTimelineUnit>,
    currentCharIndex: Int,
    zoom: Float = VISUAL_MIN_ZOOM,
    onZoomChange: (Float) -> Unit = {},
) {
    val context = LocalContext.current

    // Memoize on the unlocked visible-part set instead of raw currentCharIndex so the
    // full-SVG regex only re-runs when a new scene part actually appears.
    val sceneParts = remember(timeline) {
        timeline.filter { it.unitType == "scene_part" && !it.partId.isNullOrBlank() }
    }
    val allPartIds = remember(sceneParts) {
        sceneParts.mapNotNull { it.partId }.toSet()
    }
    val visiblePartIds = remember(sceneParts, currentCharIndex) {
        sceneParts
            .filter { currentCharIndex >= it.triggerCharIndex }
            .mapNotNull { it.partId }
            .toSet()
    }
    val renderedSvg = remember(svgString, allPartIds, visiblePartIds) {
        WhiteboardSvgBitmapRenderer.applyReveal(svgString, allPartIds, visiblePartIds)
    }

    val bitmap = remember(renderedSvg) {
        try {
            // Persist last SVG for adb pull diagnostics:
            // /sdcard/Android/data/com.ncert7.aitutorandlab/files/wb_last.svg
            context.getExternalFilesDir(null)?.resolve("wb_last.svg")?.writeText(svgString)
            val bmp = WhiteboardSvgBitmapRenderer.renderToBitmap(renderedSvg, sized = true)
            val hiddenParts = Regex("""(?i)\bopacity\s*=\s*["']0["']""").findAll(renderedSvg).count()
            Log.w(
                "SvgRenderer",
                "SVG bitmap ${bmp.width}x${bmp.height} len=${svgString.length} " +
                        "urlHash=${svgString.contains("url(#")} parts=${allPartIds.size} " +
                        "charIdx=$currentCharIndex hiddenOpacity0=$hiddenParts",
            )
            bmp
        } catch (e: Exception) {
            Log.e("SvgRenderer", "SVG render failed: ${e.message}", e)
            null
        }
    }

    var offset by remember(svgString) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val currentZoom by rememberUpdatedState(zoom)
    val currentOnZoomChange by rememberUpdatedState(onZoomChange)

    LaunchedEffect(zoom, containerSize) {
        offset = clampPanOffset(offset, zoom, containerSize)
    }

    if (bitmap != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .onSizeChanged { containerSize = it }
                .pointerInput(svgString) {
                    awaitEachGesture {
                        var zoomAccumulator = 1f
                        var panAccumulator = Offset.Zero
                        var pastTouchSlop = false
                        val touchSlop = viewConfiguration.touchSlop

                        awaitFirstDown(requireUnconsumed = false)
                        var localZoom = currentZoom
                        do {
                            val event = awaitPointerEvent()
                            val canceled = event.changes.any { it.isConsumed }
                            if (!canceled) {
                                val pointerCount = event.changes.count { it.pressed }
                                val isZoomedIn = localZoom > VISUAL_MIN_ZOOM + 0.01f

                                // At zoom == 1 with a single finger, leave drag unconsumed so
                                // normal vertical page scrolling over the board isn't swallowed.
                                if (!isZoomedIn && pointerCount < 2) {
                                    continue
                                }

                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()

                                if (!pastTouchSlop) {
                                    zoomAccumulator *= zoomChange
                                    panAccumulator += panChange

                                    val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                    val zoomMotion = abs(1f - zoomAccumulator) * centroidSize
                                    val panMotion = panAccumulator.getDistance()

                                    if (zoomMotion > touchSlop || (isZoomedIn && panMotion > touchSlop)) {
                                        pastTouchSlop = true
                                    }
                                }

                                if (pastTouchSlop) {
                                    val nextZoom = if (pointerCount >= 2 && zoomChange != 1f) {
                                        (localZoom * zoomChange).coerceIn(VISUAL_MIN_ZOOM, VISUAL_MAX_ZOOM)
                                    } else {
                                        localZoom
                                    }
                                    if (nextZoom != localZoom) {
                                        localZoom = nextZoom
                                        currentOnZoomChange(nextZoom)
                                    }
                                    if (nextZoom > VISUAL_MIN_ZOOM + 0.01f || panChange != Offset.Zero) {
                                        offset = clampPanOffset(offset + panChange, nextZoom, containerSize)
                                    }
                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) {
                                            change.consume()
                                        }
                                    }
                                }
                            }
                        } while (!canceled && event.changes.any { it.pressed })
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Whiteboard visual",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        }
    }
}

/**
 * Renders tutor markdown emphasis (*word* / **word**) as real bold, same parser as chat.
 * Markers are stripped from display; unmatched leftovers stay visible only if parsing fails closed.
 */
@Composable
private fun WhiteboardStyledText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color,
    fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    fontStyle: FontStyle = FontStyle.Normal,
    fontFamily: FontFamily? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    val processed = remember(text) { TextProcessor().process(text) }
    val annotated = remember(processed) {
        buildAnnotatedString {
            append(processed.cleanText)
            processed.boldRanges.forEach { range ->
                val start = range.first
                val end = minOf(range.last + 1, processed.cleanText.length)
                if (start < end) {
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
                }
            }
        }
    }
    Text(
        text = annotated,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        fontStyle = fontStyle,
        fontFamily = fontFamily,
        textAlign = textAlign,
        lineHeight = lineHeight,
        letterSpacing = letterSpacing,
    )
}

@Composable
fun FlowchartSection(
    steps: List<FlowchartStep>,
    timeline: List<WbRevealTimelineUnit>,
    currentCharIndex: Int,
    messageFontSp: Float = 28f,
    zoomFactor: Float = FLOW_MIN_ZOOM,
) {
    val baseScale = when (messageFontSp) {
        24f -> 0.8f
        32f -> 1.2f
        else -> 1.0f
    }
    val scale = baseScale * zoomFactor

    Card(
        shape = RoundedCornerShape(12.dp), border = BorderStroke(1.5.dp, Color(0xFFFCD34D)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFDF5)), modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            steps.forEachIndexed { index, step ->
                val stepTimeline = timeline.find { it.unitType == "process_step" && it.unitIndex == index }
                val isRevealed = stepTimeline == null || stepTimeline.triggerCharIndex <= currentCharIndex

                AnimatedVisibility(visible = isRevealed, enter = fadeIn()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (index > 0) {
                            Text("↓", fontSize = (20 * scale).sp, color = Color(0xFF4F46E5), fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 4.dp))
                        }
                        Box(
                            modifier = Modifier.fillMaxWidth(0.9f).clip(RoundedCornerShape(12.dp)).background(Color(0xFFEEF2FF))
                                .border(1.dp, Color(0xFFC7D2FE), RoundedCornerShape(12.dp)).padding((12 * scale).dp),
                            contentAlignment = Alignment.Center
                        ) {
                            WhiteboardStyledText(
                                text = step.text,
                                fontSize = (14 * scale).sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1B4B),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HandwritingExplanationSection(
    card: ExplanationCard,
    messageFontSp: Float = 28f,
    zoomFactor: Float = FLOW_MIN_ZOOM,
) {
    val baseScale = when (messageFontSp) {
        24f -> 0.8f
        32f -> 1.2f
        else -> 1.0f
    }
    val scale = baseScale * zoomFactor

    Card(
        shape = RoundedCornerShape(12.dp), border = BorderStroke(1.5.dp, Color(0xFFFCD34D)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFDF7)), modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            WhiteboardStyledText(
                text = card.title,
                fontSize = (12 * scale).sp,
                fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Italic,
                color = Color(0xFF4F46E5),
                letterSpacing = (1 * scale).sp,
            )
            Spacer(modifier = Modifier.height((6 * scale).dp))
            WhiteboardStyledText(
                text = card.text,
                fontSize = (20 * scale).sp,
                fontFamily = FontFamily.Cursive,
                color = Color(0xFF1F2937),
                lineHeight = (28 * scale).sp,
            )
        }
    }
}