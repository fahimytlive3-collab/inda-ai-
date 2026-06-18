package com.example

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.ChatMessage
import com.example.data.database.ChatSession
import com.example.data.database.SessionSnapshot
import com.example.data.repository.Citation
import com.example.ui.theme.*
import com.example.ui.viewmodel.ChatViewModel
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    private val viewModel: ChatViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background
                ) { innerPadding ->
                    MainWorkspace(
                        viewModel = viewModel,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainWorkspace(
    viewModel: ChatViewModel,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val sessions by viewModel.allSessions.collectAsStateWithLifecycle()
    val currentSessionId by viewModel.currentSessionId.collectAsStateWithLifecycle()
    val currentMessages by viewModel.currentMessages.collectAsStateWithLifecycle()
    val currentSnapshots by viewModel.currentSnapshots.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val searchThreadResults by viewModel.searchThreadHistoryResults.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    val currentSession = sessions.find { it.id == currentSessionId }

    // Dialog sheets states
    var showRenameDialog by remember { mutableStateOf<ChatSession?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showSnapshotDialog by remember { mutableStateOf(false) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = SpaceDarkRef,
                drawerContentColor = TextLightRef,
                modifier = Modifier.width(320.dp)
            ) {
                ControlNavigationPane(
                    sessions = sessions,
                    currentSessionId = currentSessionId,
                    snapshots = currentSnapshots,
                    searchResults = searchResults,
                    searchThreadResults = searchThreadResults,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { viewModel.searchQuery.value = it },
                    onSelectSession = { sessionId ->
                        viewModel.selectSession(sessionId)
                        coroutineScope.launch { drawerState.close() }
                    },
                    onNewSessionClick = { showCreateDialog = true },
                    onRenameSessionClick = { showRenameDialog = it },
                    onDeleteSessionClick = { viewModel.deleteSession(it.id) },
                    onRestoreSnapshot = { snapshot ->
                        viewModel.restoreSnapshot(snapshot)
                        coroutineScope.launch { drawerState.close() }
                    },
                    onDeleteSnapshot = { viewModel.deleteSnapshot(it.id) },
                    onDeleteHistoryItem = { viewModel.deleteThreadHistoryItem(it) }
                )
            }
        }
    ) {
        MainWorkspaceContent(
            viewModel = viewModel,
            currentSession = currentSession,
            currentMessages = currentMessages,
            onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
            onPinSnapshot = { showSnapshotDialog = true },
            modifier = modifier
        )
    }

    // Dialog for creating a Session Artifact
    if (showCreateDialog) {
        var textVal by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = SpaceSurfaceRef,
            titleContentColor = TextLightRef,
            textContentColor = TextGrayRef,
            title = { Text("New Research Project", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = textVal,
                    onValueChange = { textVal = it },
                    label = { Text("Topic/Title") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldBrightRef,
                        unfocusedBorderColor = TextGrayRef,
                        focusedLabelColor = EmeraldBrightRef,
                        unfocusedLabelColor = TextGrayRef
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val title = textVal.ifBlank { "Research Artifact ${sessions.size + 1}" }
                        viewModel.createNewSession(title)
                        showCreateDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldBrightRef)
                ) {
                    Text("Create", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = TextGrayRef)
                }
            }
        )
    }

    // Dialog for renaming a session
    showRenameDialog?.let { session ->
        var renameVal by remember { mutableStateOf(session.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = null },
            containerColor = SpaceSurfaceRef,
            titleContentColor = TextLightRef,
            textContentColor = TextGrayRef,
            title = { Text("Rename Project", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = renameVal,
                    onValueChange = { renameVal = it },
                    label = { Text("Project Name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldBrightRef,
                        unfocusedBorderColor = TextGrayRef,
                        focusedLabelColor = EmeraldBrightRef,
                        unfocusedLabelColor = TextGrayRef
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameVal.isNotBlank()) {
                            viewModel.updateSessionTitle(session.id, renameVal)
                        }
                        showRenameDialog = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldBrightRef)
                ) {
                    Text("Rename", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = null }) {
                    Text("Cancel", color = TextGrayRef)
                }
            }
        )
    }

    // Dialog to save interactive conversation Snapshots ("Save Point")
    if (showSnapshotDialog) {
        var snapshotName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSnapshotDialog = false },
            containerColor = SpaceSurfaceRef,
            titleContentColor = TextLightRef,
            textContentColor = TextGrayRef,
            title = { Text("Pin Conversation Save Point", fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    Text(
                        "Freeze the current active prompts hierarchy. You can jump back to this exact timeline state from the drawer sidebar.",
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    OutlinedTextField(
                        value = snapshotName,
                        onValueChange = { snapshotName = it },
                        label = { Text("Save Point Name") },
                        placeholder = { Text("e.g., Pre-refinement outline") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldBrightRef,
                            unfocusedBorderColor = TextGrayRef,
                            focusedLabelColor = EmeraldBrightRef,
                            unfocusedLabelColor = TextGrayRef
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = snapshotName.ifBlank { "Save Point ${currentSnapshots.size + 1}" }
                        viewModel.saveSnapshot(name)
                        showSnapshotDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldBrightRef)
                ) {
                    Text("Pin State", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSnapshotDialog = false }) {
                    Text("Cancel", color = TextGrayRef)
                }
            }
        )
    }
}

@Composable
fun ControlNavigationPane(
    sessions: List<ChatSession>,
    currentSessionId: Int?,
    snapshots: List<SessionSnapshot>,
    searchResults: List<ChatMessage>,
    searchThreadResults: List<com.example.data.database.ThreadHistoryItem>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectSession: (Int) -> Unit,
    onNewSessionClick: () -> Unit,
    onRenameSessionClick: (ChatSession) -> Unit,
    onDeleteSessionClick: (ChatSession) -> Unit,
    onRestoreSnapshot: (SessionSnapshot) -> Unit,
    onDeleteSnapshot: (SessionSnapshot) -> Unit,
    onDeleteHistoryItem: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // App header inside drawer
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_app_logo_1781753799682),
                contentDescription = "INDA AI Logo",
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, EmeraldBrightRef.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "INDA AI",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextLightRef,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "KNOWLEDGE NODE #842",
                    fontSize = 10.sp,
                    color = TealMutedRef,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }
        }

        Divider(color = SpaceCardRef, modifier = Modifier.padding(bottom = 12.dp))

        // Search Knowledge Function
        Text(
            text = "SEARCH KNOWLEDGE BASE",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = TextGrayRef,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Search keywords in logs...", fontSize = 13.sp) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = TextGrayRef,
                    modifier = Modifier.size(16.dp)
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = EmeraldBrightRef,
                unfocusedBorderColor = SpaceCardRef
            ),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (searchQuery.isNotBlank()) {
            var searchTabSelected by remember { mutableStateOf(0) } // 0 for message matches, 1 for JSON threads history
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TabButton(
                    text = "Text (${searchResults.size})",
                    selected = searchTabSelected == 0,
                    onClick = { searchTabSelected = 0 },
                    modifier = Modifier.weight(1f)
                )
                TabButton(
                    text = "JSON Logs (${searchThreadResults.size})",
                    selected = searchTabSelected == 1,
                    onClick = { searchTabSelected = 1 },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (searchTabSelected == 0) {
                Text(
                    text = "TEXT MATCHES (${searchResults.size})",
                    fontSize = 11.sp,
                    color = EmeraldGlowRef,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                LazyColumn(
                    modifier = Modifier
                        .weight(0.4f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SpaceSurfaceRef)
                        .padding(4.dp)
                ) {
                    if (searchResults.isEmpty()) {
                        item {
                            Text(
                                text = "No matches found across chats.",
                                fontSize = 12.sp,
                                color = TextGrayRef,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        items(searchResults) { match ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectSession(match.sessionId) }
                                    .padding(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (match.role == "user") Icons.Default.Person else Icons.Default.Settings,
                                        contentDescription = null,
                                        tint = if (match.role == "user") TextLightRef else EmeraldBrightRef,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (match.role == "user") "Prompt match" else "AI Model match",
                                        fontSize = 10.sp,
                                        color = TextGrayRef,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = match.text,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = TextLightRef
                                )
                            }
                            Divider(color = SpaceCardRef)
                        }
                    }
                }
            } else {
                Text(
                    text = "JSON HISTORIES (${searchThreadResults.size})",
                    fontSize = 11.sp,
                    color = AmberWarmRef,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                LazyColumn(
                    modifier = Modifier
                        .weight(0.4f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SpaceSurfaceRef)
                        .padding(4.dp)
                ) {
                    if (searchThreadResults.isEmpty()) {
                        item {
                            Text(
                                text = "No matching JSON histories.",
                                fontSize = 12.sp,
                                color = TextGrayRef,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        items(searchThreadResults) { threadItem ->
                            SearchThreadHistoryItemCard(
                                item = threadItem,
                                onSelectSession = onSelectSession,
                                onDelete = { onDeleteHistoryItem(threadItem.id) }
                            )
                        }
                    }
                }
            }
        } else {
            // Standard Research sessions view
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "KNOWLEDGE ARTIFACTS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextGrayRef
                )
                IconButton(
                    onClick = onNewSessionClick,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "New session",
                        tint = EmeraldBrightRef
                    )
                }
            }
            LazyColumn(modifier = Modifier.weight(0.5f)) {
                items(sessions) { session ->
                    val isSelected = session.id == currentSessionId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) SpaceCardRef else Color.Transparent)
                            .clickable { onSelectSession(session.id) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(0.7f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.List,
                                contentDescription = null,
                                tint = if (isSelected) EmeraldBrightRef else TextGrayRef,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = session.title,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isSelected) TextLightRef else TextGrayRef,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(modifier = Modifier.weight(0.3f), horizontalArrangement = Arrangement.End) {
                            IconButton(
                                onClick = { onRenameSessionClick(session) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Rename",
                                    tint = TextGrayRef,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            if (sessions.size > 1) {
                                IconButton(
                                    onClick = { onDeleteSessionClick(session) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = CoralRedRef.copy(alpha = 0.8f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Session Save Points section
        Text(
            text = "STORY SAVE POINTS",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = TextGrayRef,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        LazyColumn(
            modifier = Modifier
                .weight(0.3f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(SpaceSurfaceRef)
                .padding(4.dp)
        ) {
            if (snapshots.isEmpty()) {
                item {
                    Text(
                        text = "No save points pinned yet. Click bookmark pin above inside active research session.",
                        fontSize = 11.sp,
                        color = TextGrayRef,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            } else {
                items(snapshots) { snap ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.8f)
                                .clickable { onRestoreSnapshot(snap) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = null,
                                    tint = AmberWarmRef,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = snap.snapshotName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextLightRef,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()).format(Date(snap.timestamp)),
                                fontSize = 10.sp,
                                color = TextGrayRef
                            )
                        }
                        IconButton(
                            onClick = { onDeleteSnapshot(snap) },
                            modifier = Modifier.size(22.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Delete Savepoint",
                                tint = CoralRedRef,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    Divider(color = SpaceCardRef)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainWorkspaceContent(
    viewModel: ChatViewModel,
    currentSession: ChatSession?,
    currentMessages: List<ChatMessage>,
    onOpenDrawer: () -> Unit,
    onPinSnapshot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val messagesListState = rememberLazyListState()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val selectedModelId by viewModel.selectedModelId.collectAsStateWithLifecycle()

    var inputPrompt by remember { mutableStateOf("") }
    var modelSelectorExpanded by remember { mutableStateOf(false) }

    // Dialog for active Prompt refinement edit
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }

    // Scroll to the bottom on new message arrives
    LaunchedEffect(currentMessages.size) {
        if (currentMessages.isNotEmpty()) {
            messagesListState.animateScrollToItem(currentMessages.size - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SpaceDarkRef)
    ) {
        // High-polished Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SpaceSurfaceRef)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenDrawer) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Menu drawer",
                        tint = TextLightRef
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                // Circular italicized 'I' avatar logo
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(EmeraldBrightRef),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "I",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        style = androidx.compose.ui.text.TextStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = currentSession?.title?.uppercase(Locale.getDefault()) ?: "INDA AI",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextLightRef,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 130.dp),
                        letterSpacing = (-0.3).sp
                    )
                    Text(
                        text = "KNOWLEDGE NODE #842",
                        fontSize = 10.sp,
                        color = TealMutedRef,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                // Pin Save Point Snapshot Button
                IconButton(onClick = onPinSnapshot) {
                    Icon(
                        imageVector = Icons.Default.FavoriteBorder,
                        contentDescription = "Pin current save state",
                        tint = AmberWarmRef
                    )
                }

                // AI Model switcher dropdown action
                Box {
                    AssistChip(
                        onClick = { modelSelectorExpanded = true },
                        label = {
                            Text(
                                text = if (selectedModelId == "gemini-3.5-flash") "Gemini 1.5 Flash" else "Gemini 1.5 Pro",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldBrightRef
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = SpaceCardRef,
                            labelColor = EmeraldBrightRef
                        ),
                        border = BorderStroke(1.dp, EmeraldBrightRef.copy(alpha = 0.5f)),
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = EmeraldBrightRef,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.height(32.dp)
                    )

                    DropdownMenu(
                        expanded = modelSelectorExpanded,
                        onDismissRequest = { modelSelectorExpanded = false },
                        modifier = Modifier.background(SpaceSurfaceRef)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text("Gemini 1.5 Flash", color = TextLightRef, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Ultra-fast conversational answer tool", color = TextGrayRef, fontSize = 11.sp)
                                }
                            },
                            onClick = {
                                viewModel.selectedModelId.value = "gemini-3.5-flash"
                                modelSelectorExpanded = false
                            }
                        )
                        Divider(color = SpaceCardRef)
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text("Gemini 1.5 Pro", color = TextLightRef, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Deep search, reasoning, citations trace", color = TextGrayRef, fontSize = 11.sp)
                                }
                            },
                            onClick = {
                                viewModel.selectedModelId.value = "gemini-3.1-pro-preview"
                                modelSelectorExpanded = false
                            }
                        )
                    }
                }
            }
        }

        // Active Messages stream list
        Box(
            modifier = Modifier
                .weight(1.0f)
                .fillMaxWidth()
        ) {
            val activeOnly = currentMessages.filter { it.activeVersion }

            if (activeOnly.isEmpty()) {
                // Beautiful Empty Research layout
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = EmeraldBrightRef.copy(alpha = 0.4f),
                        modifier = Modifier.size(72.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Begin Transparent Investigation",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextLightRef
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Submit any prompt below. Every generation produces transparent thought trail logs, exact hash counts, citations, and allows inline model switches.",
                        fontSize = 13.sp,
                        color = TextGrayRef,
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp,
                        modifier = Modifier.widthIn(max = 280.dp)
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SpaceSurfaceRef),
                        modifier = Modifier.widthIn(max = 280.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = EmeraldBrightRef, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Privacy-First Activated", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextLightRef)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Sensitive metrics (emails, mobile numbers) are filtered automatically locally before database logs logging.",
                                fontSize = 11.sp,
                                color = TextGrayRef,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = messagesListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(activeOnly) { message ->
                        if (message.role == "user") {
                            // Find alternative edits of this prompt to allow version navigation toggling
                            val allEdits = currentMessages.filter {
                                (it.originalPromptText == message.originalPromptText && message.originalPromptText.isNotBlank()) ||
                                (it.text == message.text && it.originalPromptText.isBlank()) ||
                                (it.id == message.id)
                            }

                            UserPromptCard(
                                message = message,
                                allVersions = allEdits,
                                onRefineRequested = { editingMessage = message },
                                onSwitchVersion = { targetVersion ->
                                    viewModel.switchPromptVersion(message, targetVersion)
                                }
                            )
                        } else {
                            // Locate the user message directly preceding this response
                            val parentMessage = currentMessages.lastOrNull { m ->
                                m.role == "user" && m.timestamp < message.timestamp && m.activeVersion
                            }

                            AIResponseCard(
                                message = message,
                                parentMessage = parentMessage,
                                selectedModelId = selectedModelId,
                                onRetryWithModel = { userMsg, targetModel ->
                                    viewModel.retryWithModel(userMsg, targetModel)
                                },
                                onShareAsDocument = { msg ->
                                    val formattedDoc = formatMessageToDocument(msg)
                                    clipboardManager.setText(AnnotatedString(formattedDoc))
                                    Toast.makeText(context, "Full research text with credentials, citations, and thought processes copied!", Toast.LENGTH_LONG).show()
                                }
                            )
                        }
                    }
                }
            }

            // Global loading bar
            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    color = EmeraldBrightRef,
                    trackColor = SpaceCardRef
                )
            }
        }

        // Input workspace panel
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(SpaceSurfaceRef)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputPrompt,
                    onValueChange = { inputPrompt = it },
                    placeholder = { Text("Ask or search anything...", fontSize = 14.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldBrightRef,
                        unfocusedBorderColor = SpaceCardRef
                    ),
                    maxLines = 4,
                    modifier = Modifier.weight(1.0f)
                )

                Spacer(modifier = Modifier.width(10.dp))

                FloatingActionButton(
                    onClick = {
                        if (inputPrompt.isNotBlank() && !isLoading) {
                            viewModel.sendPrompt(inputPrompt.trim())
                            inputPrompt = ""
                            keyboardController?.hide()
                        }
                    },
                    containerColor = if (inputPrompt.isNotBlank() && !isLoading) EmeraldBrightRef else SpaceCardRef,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Send,
                        contentDescription = "Send prompt",
                        tint = if (inputPrompt.isNotBlank() && !isLoading) Color.White else TextGrayRef
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = EmeraldBrightRef,
                    modifier = Modifier.size(10.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Encrypted local SQLite. Active mask layer protects user details.",
                    fontSize = 10.sp,
                    color = TextGrayRef
                )
            }
        }
    }

    // Inline prompt Edit refinement dialog
    editingMessage?.let { oldMsg ->
        var editPromptValue by remember { mutableStateOf(oldMsg.text) }
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            containerColor = SpaceSurfaceRef,
            titleContentColor = TextLightRef,
            textContentColor = TextGrayRef,
            title = { Text("Refine Query (Create Version)", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = editPromptValue,
                    onValueChange = { editPromptValue = it },
                    label = { Text("Refine text") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldBrightRef,
                        unfocusedBorderColor = TextGrayRef,
                        focusedLabelColor = EmeraldBrightRef,
                        unfocusedLabelColor = TextGrayRef
                    ),
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editPromptValue.isNotBlank()) {
                            viewModel.refinePrompt(oldMsg, editPromptValue.trim())
                        }
                        editingMessage = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldBrightRef)
                ) {
                    Text("Refine Prompt", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) {
                    Text("Cancel", color = TextGrayRef)
                }
            }
        )
    }
}

@Composable
fun UserPromptCard(
    message: ChatMessage,
    allVersions: List<ChatMessage>,
    onRefineRequested: () -> Unit,
    onSwitchVersion: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 32.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.End
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SpaceSurfaceRef),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.border(1.dp, SpaceCardRef, RoundedCornerShape(24.dp)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Header of User Prompt Card: version badge left, timestamp right
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .background(Color(0xFFEEF2FF)) // Indigo-50
                            .padding(horizontal = 8.dp, vertical = 2.5.dp)
                    ) {
                        Text(
                            text = "Prompt v${message.promptVersion}",
                            color = EmeraldBrightRef, // Indigo-600
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }
                    Text(
                        text = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.getDefault()).format(Date(message.timestamp)),
                        color = TextGrayRef,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Core of User Prompt
                Text(
                    text = message.text,
                    fontSize = 14.sp,
                    color = TextLightRef,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 20.sp
                )

                Spacer(modifier = Modifier.height(12.dp))
                Divider(color = SpaceCardRef.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Inline version navigation controls (Prompt Versioning)
                    if (allVersions.size > 1) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val sortedVersions = allVersions.sortedBy { it.promptVersion }
                            val currentIndex = sortedVersions.indexOfFirst { it.id == message.id }

                            IconButton(
                                onClick = {
                                    if (currentIndex > 0) {
                                        onSwitchVersion(sortedVersions[currentIndex - 1].promptVersion)
                                    }
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowBack,
                                    contentDescription = "Prev prompt version",
                                    tint = if (currentIndex > 0) EmeraldBrightRef else TextGrayRef,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            Text(
                                text = "${currentIndex + 1} / ${allVersions.size}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = TextLightRef
                            )

                            IconButton(
                                onClick = {
                                    if (currentIndex < sortedVersions.size - 1) {
                                        onSwitchVersion(sortedVersions[currentIndex + 1].promptVersion)
                                    }
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ArrowForward,
                                    contentDescription = "Next prompt version",
                                    tint = if (currentIndex < sortedVersions.size - 1) EmeraldBrightRef else TextGrayRef,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    } else {
                        // Standard version tag indicating v1.0 original
                        Text(
                            text = "Original v1.0",
                            fontSize = 11.sp,
                            color = TextGrayRef,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Edit button to refine prompt
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onRefineRequested() }
                            .padding(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Refine prompt",
                            tint = EmeraldBrightRef,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Refine prompt",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldBrightRef
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AIResponseCard(
    message: ChatMessage,
    parentMessage: ChatMessage?,
    selectedModelId: String,
    onRetryWithModel: (ChatMessage, String) -> Unit,
    onShareAsDocument: (ChatMessage) -> Unit
) {
    var showThoughtTrail by remember { mutableStateOf(false) }

    val citations: List<Citation> = remember(message.citationsJson) {
        try {
            val listType = Types.newParameterizedType(List::class.java, Citation::class.java)
            Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
                .adapter<List<Citation>>(listType)
                .fromJson(message.citationsJson) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 24.dp, bottom = 8.dp)
    ) {
        // High Contrast Badge Metadata Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 6.dp, start = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEEF2FF)), // Light indigo bg
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = null,
                    tint = EmeraldBrightRef, // Indigo accent
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "INDA COGNITIVE MODULE",
                fontSize = 11.sp,
                color = EmeraldBrightRef,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "• UTC ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestamp))}",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = TextGrayRef
            )
        }

        // Response Card Surface: bg-white rounded-[32px] p-5 shadow-md with bottom border in indigo
        Card(
            colors = CardDefaults.cardColors(containerColor = SpaceSurfaceRef),
            shape = RoundedCornerShape(32.dp),
            modifier = Modifier
                .border(1.dp, SpaceCardRef, RoundedCornerShape(32.dp))
                .border(3.dp, Color(0xFFC7D2FE), RoundedCornerShape(32.dp)) // border-b-4 border-indigo-200 representation
                .shadow(2.dp, RoundedCornerShape(32.dp)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                // Header inside Response box: "Synthesis Report"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Verified Result",
                        tint = EmeraldBrightRef,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Synthesis Report",
                        fontSize = 17.sp,
                        color = TextLightRef,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp
                    )
                }

                // Core Model Response Text Body (Leading-relaxed text-slate-700)
                Text(
                    text = message.text,
                    fontSize = 14.sp,
                    color = Color(0xFF334155), // Fine-crafted Slate-700 for optimum reading
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Feature 1: Expandable Thought Trails console (bg-slate-900 rounded-[24px])
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(ThoughtBackRef) // slate-900
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showThoughtTrail = !showThoughtTrail }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Pulsing / Glow Emerald indicator
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(ThoughtHeaderRef) // Emerald-500
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "THOUGHT TRAIL",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                color = ThoughtHeaderRef
                            )
                        }
                        Icon(
                            imageVector = if (showThoughtTrail) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "Toggle trace logs",
                            tint = ThoughtHeaderRef,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = showThoughtTrail,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .background(ThoughtBackRef)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "TRACING METADATA",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = ThoughtHeaderRef.copy(alpha = 0.8f),
                                letterSpacing = 0.5.sp
                            )

                            // Render mock/actual structured JSON metadata as machine-readable
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = Color(0xFF94A3B8), fontFamily = FontFamily.Monospace)) {
                                        append("{\n")
                                        append("  \"timestamp\": ")
                                        withStyle(SpanStyle(color = Color(0xFFF59E0B))) { append("\"${SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.getDefault()).format(Date(message.timestamp))}\"") }
                                        append(",\n  \"prompt_hash\": ")
                                        withStyle(SpanStyle(color = Color(0xFFF59E0B))) { append("\"${message.promptHash}\"") }
                                        append(",\n  \"model_variant\": ")
                                        withStyle(SpanStyle(color = Color(0xFFFA8C16))) { append("\"${message.modelId}\"") }
                                        append(",\n  \"trace_tokens\": ")
                                        withStyle(SpanStyle(color = Color(0xFF10B981))) { append("${message.tokensUsed}") }
                                        append(",\n  \"citations_tracked\": ")
                                        withStyle(SpanStyle(color = Color(0xFF38BDF8))) { append(citations.size.toString()) }
                                        append("\n}")
                                    }
                                },
                                fontSize = 11.sp,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )

                            Divider(color = Color(0xFF334155), modifier = Modifier.padding(vertical = 6.dp))

                            Text(
                                text = "COGNITIVE INVESTIGATION LOGS",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = ThoughtHeaderRef.copy(alpha = 0.8f),
                                letterSpacing = 0.5.sp,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            Text(
                                text = message.thoughtTrail.ifEmpty { "Trace details executed perfectly on standard background thread." },
                                fontSize = 11.sp,
                                color = Color(0xFFCBD5E1), // slate-300
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                // Citations / Research Sources (Slate-100 items inside white container)
                if (citations.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Divider(color = SpaceCardRef.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(10.dp))
                    
                    Row(
                        modifier = Modifier
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        citations.forEachIndexed { i, source ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SpaceDarkRef) // Slate-100 bg
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "[${i + 1}]",
                                        color = EmeraldBrightRef,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = source.title,
                                        color = TextLightRef,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 100.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Divider(color = SpaceCardRef.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(10.dp))

                // Actionable Logs Row (Retry on model variant, Share as document)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Retry with opposite model
                    if (parentMessage != null) {
                        val otherModel = if (message.modelId == "gemini-3.5-flash") "gemini-3.1-pro-preview" else "gemini-3.5-flash"
                        val otherModelLabel = if (message.modelId == "gemini-3.5-flash") "Gemini 1.5 Pro" else "Gemini 1.5 Flash"
                        Button(
                            onClick = { onRetryWithModel(parentMessage, otherModel) },
                            colors = ButtonDefaults.buttonColors(containerColor = SpaceDarkRef), // elegant slate bg
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp),
                            border = BorderStroke(1.dp, SpaceCardRef),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = EmeraldBrightRef,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Retry with $otherModelLabel",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextLightRef
                                )
                            }
                        }
                    } else {
                        Box {}
                    }

                    // Share as high-precision Document
                    TextButton(
                        onClick = { onShareAsDocument(message) },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                tint = EmeraldBrightRef,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Share Document",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldBrightRef
                            )
                        }
                    }
                }
            }
        }
    }
}

// Format the model response, reasoning steps, and citations list elegantly as shareable documentation
fun formatMessageToDocument(message: ChatMessage): String {
    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.getDefault()).format(Date(message.timestamp))
    return """
========================================
 INDA AI - RESEARCH DOCUMENT REPORT
========================================
Timestamp: $dateStr
Model ID: ${message.modelId}
Prompt Hash: ${message.promptHash}
Tokens Count: ${message.tokensUsed}
----------------------------------------

--- CORE RESEARCH RESPONSE ---
${message.text}

--- COGNITIVE THOUGHT TRAIL ---
${message.thoughtTrail.ifEmpty { "Default standard background execution trace." }}

--- CORE CREDENTIALS / CITATIONS ---
${message.citationsJson}

========================================
Produced securely via Inda AI local sandbox.
========================================
    """.trimIndent()
}

@Composable
fun TabButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) EmeraldBrightRef else SpaceSurfaceRef)
            .border(1.dp, if (selected) Color.Transparent else SpaceCardRef, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else TextGrayRef,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SearchThreadHistoryItemCard(
    item: com.example.data.database.ThreadHistoryItem,
    onSelectSession: (Int) -> Unit,
    onDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    
    Card(
        colors = CardDefaults.cardColors(containerColor = SpaceDarkRef),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .border(1.dp, SpaceCardRef, RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(0.8f).clickable { onSelectSession(item.sessionId) }
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = EmeraldBrightRef,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date(item.timestamp)),
                        color = TextLightRef,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                IconButton(onClick = onDelete, modifier = Modifier.size(20.dp)) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = CoralRedRef.copy(alpha = 0.8f),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(4.dp))
            
            // Show prompt preview
            Text(
                text = "Prompt: ${item.prompt}",
                fontSize = 12.sp,
                color = TextLightRef,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            
            // Show response snippet
            Text(
                text = "Reply: ${item.response}",
                fontSize = 11.sp,
                color = TextGrayRef,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Buttons row: Expand JSON and Copy
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.height(24.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = EmeraldBrightRef,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (expanded) "Hide JSON" else "View Structured JSON",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldBrightRef
                        )
                    }
                }
                
                if (expanded) {
                    IconButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(item.threadJson))
                            Toast.makeText(context, "Thread JSON copied to clipboard!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Copy JSON",
                            tint = EmeraldGlowRef,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
            
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ThoughtBackRef)
                        .padding(8.dp)
                ) {
                    Text(
                        text = item.threadJson,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = Color(0xFFCBD5E1),
                        lineHeight = 14.sp
                    )
                }
            }
        }
    }
}
