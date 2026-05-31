package com.example

import android.app.AlertDialog
import android.content.Context
import android.widget.Toast
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.ViewModelProvider
import coil.compose.AsyncImage
import com.example.database.AppDatabase
import com.example.database.PdfDocumentHistory
import com.example.database.PdfRepository
import com.example.ui.theme.MyApplicationTheme
import com.example.utils.PdfCompressQuality
import com.example.utils.PdfImageScale
import com.example.utils.PdfMargin
import com.example.utils.PdfPageSize
import com.example.viewmodel.ConversionState
import com.example.viewmodel.PdfViewModel
import com.example.viewmodel.PdfViewModelFactory
import java.io.File

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Local SQLite Room database and repository initialization
        val database = AppDatabase.getDatabase(this)
        val repository = PdfRepository(database.pdfDocumentDao())
        val viewModelFactory = PdfViewModelFactory(repository)
        val viewModel = ViewModelProvider(this, viewModelFactory)[PdfViewModel::class.java]

        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    MainAppContent(
                        viewModel = viewModel,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

// Global Color Palette for the Cosmic Slate Theme
val CosmicDarkBg = Color(0xFF0F172A)      // Rich slate background
val CosmicCardBg = Color(0xFF1E293B)      // Soft slate card background
val CosmicPrimary = Color(0xFF6366F1)     // Indigo accent
val CosmicSecondary = Color(0xFF38BDF8)   // Sky blue accent
val CosmicSuccess = Color(0xFF34D399)     // Emerald green
val CosmicTextPrimary = Color(0xFFF1F5F9) // Clean white/grey body text
val CosmicTextSecondary = Color(0xFF94A3B8) // Slate secondary caption text

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainAppContent(
    viewModel: PdfViewModel,
    modifier: Modifier = Modifier
) {
    val activeTab by viewModel.activeTab.collectAsState()
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CosmicDarkBg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Modern Visual Styled App Title bar
            CenterAlignedTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = CosmicSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Photo to PDF",
                            color = CosmicTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color.Transparent
                )
            )

            // Modern Navigation Tabs
            TabRow(
                selectedTabIndex = activeTab,
                containerColor = Color.Transparent,
                contentColor = CosmicTextPrimary,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[activeTab]),
                        color = CosmicPrimary,
                        height = 3.dp
                    )
                },
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CosmicCardBg)
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { viewModel.selectTab(0) },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Converter", fontWeight = FontWeight.Bold)
                        }
                    },
                    modifier = Modifier.testTag("converter_tab")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { viewModel.selectTab(1) },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.List,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Library", fontWeight = FontWeight.Bold)
                        }
                    },
                    modifier = Modifier.testTag("library_tab")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Tab Views Switch
            Crossfade(targetState = activeTab, label = "tab_fade") { target ->
                when (target) {
                    0 -> ConverterScreen(viewModel = viewModel)
                    1 -> LibraryScreen(viewModel = viewModel)
                }
            }
        }

        // Overlay dialogs
        DialogsAndOverlays(viewModel = viewModel)
    }
}

@Composable
fun ConverterScreen(viewModel: PdfViewModel) {
    val selectedUris by viewModel.selectedImageUris.collectAsState()
    val options by viewModel.options.collectAsState()
    val documentName by viewModel.documentName.collectAsState()
    val context = LocalContext.current

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                viewModel.addImages(uris)
            }
        }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Image Queue Header Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = CosmicCardBg),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (selectedUris.isEmpty()) "Select Photos to Begin" else "${selectedUris.size} Photo(s) Loaded",
                    color = CosmicTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (selectedUris.isEmpty()) {
                    // Stylized Empty Slate
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(CosmicPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = CosmicSecondary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Import raw images, receipts, or documents\nto convert them offline into structured PDFs.",
                            color = CosmicTextSecondary,
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                } else {
                    // Selected Image Row with Arrange / Delete Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        selectedUris.forEachIndexed { index, uri ->
                            Box(
                                modifier = Modifier
                                    .size(110.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.5f))
                            ) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Thumbnail $index",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )

                                // Overlay Label / Index
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(CosmicPrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                // Delete Button Overlay (Top Right)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.6f))
                                        .clickable { viewModel.removeImage(index) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }

                                // Reorder Action Overlay (Bottom Left/Right as arrows)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .background(Color.Black.copy(alpha = 0.6f))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { viewModel.moveImage(index, up = true) },
                                        enabled = index > 0,
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowLeft,
                                            contentDescription = "Move left",
                                            tint = if (index > 0) CosmicSecondary else Color.Gray,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { viewModel.moveImage(index, up = false) },
                                        enabled = index < selectedUris.size - 1,
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowRight,
                                            contentDescription = "Move right",
                                            tint = if (index < selectedUris.size - 1) CosmicSecondary else Color.Gray,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Action Picker Buttons in Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            imagePickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("select_photos_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = CosmicPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Photos", fontWeight = FontWeight.Bold)
                    }

                    if (selectedUris.isNotEmpty()) {
                        Button(
                            onClick = { viewModel.clearSelected() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Delete, contentDescription = "Clear all selected photos")
                        }
                    }
                }
            }
        }

        // Custom Document Name Configuration Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = CosmicCardBg),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "Document Properties",
                    color = CosmicTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = documentName,
                    onValueChange = { viewModel.setDocumentName(it) },
                    label = { Text("PDF File Name") },
                    trailingIcon = {
                        IconButton(onClick = { viewModel.generateDefaultDocumentName() }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Generate randomized name",
                                tint = CosmicSecondary
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = CosmicTextPrimary,
                        unfocusedTextColor = CosmicTextPrimary,
                        focusedBorderColor = CosmicPrimary,
                        unfocusedBorderColor = Color(0xFF475569),
                        cursorColor = CosmicPrimary
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pdf_name_input")
                )
            }
        }

        // PDF Conversion Layout options Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            colors = CardDefaults.cardColors(containerColor = CosmicCardBg),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Text(
                    text = "Layout & Print Settings",
                    color = CosmicTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(16.dp))

                // Page dimensions Selector (Fit image / A4)
                Text("Page Dimensions", color = CosmicTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PdfPageSize.values().forEach { size ->
                        FilterChip(
                            selected = options.pageSize == size,
                            onClick = { viewModel.setPageSize(size) },
                            label = { Text(size.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = CosmicTextSecondary,
                                selectedLabelColor = Color.White,
                                selectedContainerColor = CosmicPrimary
                            )
                        )
                    }
                }

                // Conditionally show Image Scaling Fit/Stretch options only for non-fit size
                if (options.pageSize != PdfPageSize.FIT_IMAGE) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Image Auto-Scaling", color = CosmicTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PdfImageScale.values().forEach { scale ->
                            FilterChip(
                                selected = options.imageScale == scale,
                                onClick = { viewModel.setImageScale(scale) },
                                label = { Text(scale.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    labelColor = CosmicTextSecondary,
                                    selectedLabelColor = Color.White,
                                    selectedContainerColor = CosmicPrimary
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Page Border Margin
                Text("Page Border Margins", color = CosmicTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PdfMargin.values().forEach { margin ->
                        FilterChip(
                            selected = options.margin == margin,
                            onClick = { viewModel.setMargin(margin) },
                            label = { Text(margin.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                labelColor = CosmicTextSecondary,
                                selectedLabelColor = Color.White,
                                selectedContainerColor = CosmicPrimary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // File Compression Quality (Very important for big photos)
                Text("Render Compression Quality", color = CosmicTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PdfCompressQuality.values().forEach { quality ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setCompressQuality(quality) },
                            colors = CardDefaults.cardColors(
                                containerColor = if (options.compressQuality == quality) {
                                    CosmicPrimary.copy(alpha = 0.25f)
                                } else {
                                    Color.Black.copy(alpha = 0.15f)
                                }
                            ),
                            border = if (options.compressQuality == quality) {
                                CardDefaults.outlinedCardBorder().copy(brush = Brush.linearGradient(listOf(CosmicSecondary, CosmicPrimary)))
                            } else {
                                null
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = options.compressQuality == quality,
                                    onClick = { viewModel.setCompressQuality(quality) },
                                    colors = RadioButtonDefaults.colors(selectedColor = CosmicSecondary)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = quality.displayName,
                                        color = CosmicTextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = when(quality) {
                                            PdfCompressQuality.LOW -> "Optimized for smallest size — standard text documents"
                                            PdfCompressQuality.MEDIUM -> "Perfect hybrid balance of resolution & file size limit"
                                            PdfCompressQuality.HIGH -> "Lossless representation — massive files (slow)"
                                        },
                                        color = CosmicTextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Core Build Convert Button
        Button(
            onClick = { viewModel.convertImagesToPdf(context) },
            enabled = selectedUris.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("convert_btn"),
            colors = ButtonDefaults.buttonColors(
                containerColor = CosmicPrimary,
                disabledContainerColor = Color(0xFF334155)
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = if (selectedUris.isNotEmpty()) Color.White else Color.Gray
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "COMPILE TO PDF",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = if (selectedUris.isNotEmpty()) Color.White else Color.Gray
            )
        }

        Spacer(modifier = Modifier.height(48.dp))
    }
}

@Composable
fun LibraryScreen(viewModel: PdfViewModel) {
    val historyItems by viewModel.pdfHistories.collectAsState()
    val context = LocalContext.current
    var fileToRename by remember { mutableStateOf<PdfDocumentHistory?>(null) }
    var renameInputName by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }

    if (showRenameDialog && fileToRename != null) {
        Dialog(onDismissRequest = { showRenameDialog = false }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CosmicCardBg),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Text(
                        text = "Rename Document",
                        color = CosmicTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = renameInputName,
                        onValueChange = { renameInputName = it },
                        label = { Text("New File Name") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = CosmicTextPrimary,
                            unfocusedTextColor = CosmicTextPrimary,
                            focusedBorderColor = CosmicPrimary,
                            unfocusedBorderColor = Color(0xFF475569)
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showRenameDialog = false }) {
                            Text("Cancel", color = CosmicTextSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val item = fileToRename
                                if (item != null && renameInputName.trim().isNotEmpty()) {
                                    var newName = renameInputName.trim()
                                    if (!newName.endsWith(".pdf", ignoreCase = true)) {
                                        newName = "$newName.pdf"
                                    }

                                    // Perform physical rename of the file
                                    try {
                                        val oldFile = File(item.filePath)
                                        if (oldFile.exists()) {
                                            val newFile = File(oldFile.parentFile, newName)
                                            if (oldFile.renameTo(newFile)) {
                                                // Update in Db
                                                val updatedRecord = item.copy(
                                                    fileName = newName,
                                                    filePath = newFile.absolutePath
                                                )
                                                viewModel.updateHistoryItem(updatedRecord)
                                                Toast.makeText(context, "Renamed successfully", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "Rename failed physically", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                showRenameDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CosmicPrimary)
                        ) {
                            Text("Rename")
                        }
                    }
                }
            }
        }
    }

    if (historyItems.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(CosmicPrimary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = CosmicTextSecondary,
                    modifier = Modifier.size(40.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "Library is Empty",
                color = CosmicTextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Any generated PDFs will appear securely\nin this offline library to view, open, and share.",
                color = CosmicTextSecondary,
                textAlign = TextAlign.Center,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            items(historyItems, key = { it.id }) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.openPdfFile(context, item.filePath) }
                        .testTag("pdf_history_item_${item.id}"),
                    colors = CardDefaults.cardColors(containerColor = CosmicCardBg),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // Document Icon Indicator
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFEF4444).copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Done,
                                    contentDescription = "PDF Document",
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))

                            // Metadata Content Column
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.fileName,
                                    color = CosmicTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${item.pageCount} page(s)  •  ${viewModel.formatFileSize(item.fileSizeBytes)}  •  ${item.pageSize}",
                                    color = CosmicTextSecondary,
                                    fontSize = 11.sp
                                )
                            }

                            // Quick Rename Button
                            IconButton(
                                onClick = {
                                    fileToRename = item
                                    renameInputName = item.fileName.removeSuffix(".pdf")
                                    showRenameDialog = true
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Rename document",
                                    tint = CosmicSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Divider(
                            color = Color(0xFF334155),
                            thickness = 1.dp,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )

                        // Action Panel Row representing Sharing and Management keys
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = viewModel.formatTimestamp(item.dateCreatedMillis),
                                color = CosmicTextSecondary,
                                fontSize = 10.sp,
                                modifier = Modifier.weight(1f)
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                // Open Key
                                TextButton(
                                    onClick = { viewModel.openPdfFile(context, item.filePath) },
                                    colors = ButtonDefaults.textButtonColors(contentColor = CosmicSecondary),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(12.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Open", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                // Share Key
                                IconButton(
                                    onClick = { viewModel.sharePdfFile(context, item.filePath) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Share,
                                        contentDescription = "Share PDF file",
                                        tint = CosmicSuccess,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                // Delete Key
                                IconButton(
                                    onClick = {
                                        AlertDialog.Builder(context)
                                            .setTitle("Delete Document?")
                                            .setMessage("This will permanently delete '${item.fileName}' from your device storage.")
                                            .setPositiveButton("Delete") { _, _ ->
                                                viewModel.deleteHistoryItem(context, item)
                                                Toast.makeText(context, "Deleted document", Toast.LENGTH_SHORT).show()
                                            }
                                            .setNegativeButton("Cancel", null)
                                            .show()
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete PDF file from history",
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(16.dp)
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

@Composable
fun DialogsAndOverlays(viewModel: PdfViewModel) {
    val conversionState by viewModel.conversionState.collectAsState()
    val context = LocalContext.current

    when (val state = conversionState) {
        is ConversionState.Idle -> { /* Do nothing */ }

        is ConversionState.Converting -> {
            Dialog(onDismissRequest = { /* Prevent dismiss when processing */ }) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CosmicCardBg),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator(
                            color = CosmicSecondary,
                            strokeWidth = 4.dp,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = "Building PDF...",
                            color = CosmicTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.progressText,
                            color = CosmicTextSecondary,
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        LinearProgressIndicator(
                            progress = { state.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = CosmicSecondary,
                            trackColor = Color(0xFF334155),
                        )
                    }
                }
            }
        }

        is ConversionState.Success -> {
            Dialog(onDismissRequest = { viewModel.resetConversionState() }) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CosmicCardBg),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .testTag("conversion_success_dialog")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Success Celebration Badge
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(CosmicSuccess.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Success",
                                tint = CosmicSuccess,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "PDF Generated Successfully!",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.file.name,
                            color = CosmicTextSecondary,
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${state.pageCount} pages  •  ${viewModel.formatFileSize(state.fileSizeBytes)}",
                            color = CosmicTextSecondary,
                            fontSize = 11.sp
                        )
                        
                        Spacer(modifier = Modifier.height(24.dp))

                        // Action Buttons in Column
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { 
                                    viewModel.openPdfFile(context, state.file.absolutePath)
                                    viewModel.resetConversionState()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = CosmicPrimary),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Generated PDF", fontWeight = FontWeight.Bold)
                                }
                            }

                            Button(
                                onClick = { 
                                    viewModel.sharePdfFile(context, state.file.absolutePath)
                                    viewModel.resetConversionState()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                                border = ButtonDefaults.outlinedButtonBorder.copy(brush = Brush.linearGradient(listOf(CosmicSecondary, CosmicPrimary))),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(imageVector = Icons.Default.Share, contentDescription = null, tint = CosmicSecondary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share Document", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }

                            TextButton(
                                onClick = { viewModel.resetConversionState() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Dismiss", color = CosmicTextSecondary)
                            }
                        }
                    }
                }
            }
        }

        is ConversionState.Error -> {
            Dialog(onDismissRequest = { viewModel.resetConversionState() }) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CosmicCardBg),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEF4444).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Error icon",
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Conversion Failed",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.message,
                            color = CosmicTextSecondary,
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = { viewModel.resetConversionState() },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = CosmicPrimary),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Try Again", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}


