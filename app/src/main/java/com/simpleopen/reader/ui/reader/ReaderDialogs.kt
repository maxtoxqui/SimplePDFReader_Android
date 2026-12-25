package com.simpleopen.reader.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.BorderColor
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.simpleopen.reader.domain.model.AnnotationColor
import com.simpleopen.reader.domain.model.DocumentComment
import com.simpleopen.reader.domain.model.DocumentFlag
import com.simpleopen.reader.domain.model.DocumentHighlight
import com.simpleopen.reader.domain.model.DocumentType
import com.simpleopen.reader.domain.model.HighlightKind
import com.simpleopen.reader.domain.model.SearchMatch

@Composable
fun PasswordPdfDialog(
    documentName: String,
    isError: Boolean,
    isSubmitting: Boolean,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onSubmitPassword: (String) -> Unit,
    onCancel: () -> Unit
) {
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    AlertDialog(
        onDismissRequest = { /* Keep modal locked until Unlock or Cancel */ },
        containerColor = palette.chromeBackground,
        titleContentColor = palette.primaryInk,
        textContentColor = palette.secondaryInk,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(26.dp)
            )
        },
        title = {
            Text(
                text = strings.passwordRequiredTitle,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                    color = palette.primaryInk
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (documentName.isNotBlank()) {
                    Text(
                        text = documentName,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = palette.primaryInk
                        )
                    )
                }

                Text(
                    text = strings.passwordRequiredBody,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = palette.secondaryInk
                    )
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    enabled = !isSubmitting,
                    isError = isError,
                    label = { Text(text = strings.passwordFieldLabel) },
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = if (passwordVisible) {
                                    strings.hidePassword
                                } else {
                                    strings.showPassword
                                },
                                tint = palette.secondaryInk
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (password.isNotEmpty() && !isSubmitting) {
                                onSubmitPassword(password)
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.hairline,
                        focusedLabelColor = palette.accent,
                        unfocusedLabelColor = palette.secondaryInk,
                        focusedTextColor = palette.primaryInk,
                        unfocusedTextColor = palette.primaryInk,
                        cursorColor = palette.accent,
                        errorBorderColor = palette.errorColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )

                if (isError) {
                    Text(
                        text = strings.passwordIncorrectError,
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp,
                            color = palette.errorColor
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitPassword(password) },
                enabled = password.isNotEmpty() && !isSubmitting,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                )
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = palette.onAccent
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(text = strings.unlockAction)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                enabled = !isSubmitting
            ) {
                Text(
                    text = strings.cancelAction,
                    color = palette.secondaryInk
                )
            }
        }
    )
}

@Composable
fun GoToPageDialog(
    currentPageZeroBased: Int,
    pageCount: Int,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onJumpToPageZeroBased: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val safeTotal = pageCount.coerceAtLeast(1)
    var inputText by rememberSaveable {
        mutableStateOf((currentPageZeroBased + 1).coerceIn(1, safeTotal).toString())
    }
    var showError by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val submit = {
        val parsed = inputText.trim().toIntOrNull()
        if (parsed != null && parsed in 1..safeTotal) {
            showError = false
            onJumpToPageZeroBased(parsed - 1)
        } else {
            showError = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.chromeBackground,
        titleContentColor = palette.primaryInk,
        textContentColor = palette.secondaryInk,
        title = {
            Text(
                text = strings.goToPageTitle,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 20.sp,
                    color = palette.primaryInk
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { raw ->
                        inputText = raw.filter { it.isDigit() }.take(6)
                        showError = false
                    },
                    singleLine = true,
                    isError = showError,
                    label = { Text(text = strings.goToPageHint(safeTotal)) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(onGo = { submit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.hairline,
                        focusedLabelColor = palette.accent,
                        unfocusedLabelColor = palette.secondaryInk,
                        focusedTextColor = palette.primaryInk,
                        unfocusedTextColor = palette.primaryInk,
                        cursorColor = palette.accent,
                        errorBorderColor = palette.errorColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )

                if (showError) {
                    Text(
                        text = strings.goToPageInvalid(safeTotal),
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontSize = 12.sp,
                            color = palette.errorColor
                        )
                    )
                }

                if (safeTotal > 2) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { onJumpToPageZeroBased(0) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, palette.hairline),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${strings.firstPage} (1)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontSize = 12.sp, color = palette.primaryInk)
                            )
                        }
                        OutlinedButton(
                            onClick = { onJumpToPageZeroBased(safeTotal - 1) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, palette.hairline),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${strings.lastPage} ($safeTotal)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(fontSize = 12.sp, color = palette.primaryInk)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = submit,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                )
            ) {
                Text(text = strings.goAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = strings.cancelAction, color = palette.secondaryInk)
            }
        }
    )
}

@Composable
fun SearchMatchesListDialog(
    docType: DocumentType,
    query: String,
    matches: List<SearchMatch>,
    currentMatchIndex: Int,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onSelectMatch: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.chromeBackground,
            border = BorderStroke(1.dp, palette.hairline),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
        ) {
            Column(modifier = Modifier.padding(vertical = 14.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.allMatchesTitle(matches.size),
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 18.sp,
                            color = palette.primaryInk
                        )
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = strings.closeAction,
                            tint = palette.secondaryInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(thickness = 0.8.dp, color = palette.hairline)

                LazyColumn(
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    itemsIndexed(
                        items = matches,
                        key = { index, _ -> "match_row_$index" }
                    ) { idx, match ->
                        val isSelected = idx == currentMatchIndex
                        val locationBadge = if (docType == DocumentType.MARKDOWN) {
                            strings.matchInSection(match.pageIndex + 1)
                        } else {
                            strings.matchOnPage(match.pageIndex + 1)
                        }
                        val highlighted = remember(match.snippet, query, palette.theme, isSelected) {
                            ReaderTextHighlighter.buildHighlightedPlainText(
                                text = match.snippet,
                                query = query,
                                palette = palette,
                                emphasizeFirstMatch = isSelected
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectMatch(idx) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = locationBadge,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp,
                                        color = if (isSelected) palette.accent else palette.secondaryInk
                                    )
                                )
                                Text(
                                    text = "#${idx + 1}",
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 11.sp,
                                        color = palette.secondaryInk
                                    )
                                )
                            }

                            Text(
                                text = highlighted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontFamily = FontFamily.Serif,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.sp,
                                    color = palette.primaryInk
                                )
                            )
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = palette.hairline.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HighlightQuickActionDialog(
    highlight: DocumentHighlight,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onChangeColor: (AnnotationColor) -> Unit,
    onSaveComment: (String?) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var commentDraft by remember(highlight.id, highlight.comment) {
        mutableStateOf(highlight.comment.orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.chromeBackground,
        titleContentColor = palette.primaryInk,
        textContentColor = palette.secondaryInk,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color(highlight.color.argb))
                    )
                    Text(
                        text = strings.editHighlightTitle,
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 19.sp,
                            color = palette.primaryInk
                        )
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = strings.deleteAction,
                        tint = palette.errorColor
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val preview = when {
                    highlight.quotedText.isNotBlank() -> "“${highlight.quotedText}”"
                    highlight.kind == HighlightKind.PDF_FREEHAND ->
                        strings.freehandHighlightLabel(highlight.pageIndex + 1)
                    else -> strings.matchOnPage(highlight.pageIndex + 1)
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(highlight.color.argb).copy(alpha = 0.2f),
                    border = BorderStroke(0.8.dp, Color(highlight.color.argb).copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = preview,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = palette.primaryInk
                        )
                    )
                }

                // 5 editorial color dots
                AnnotationColorPickerRow(
                    selectedColor = highlight.color,
                    palette = palette,
                    strings = strings,
                    onSelectColor = onChangeColor
                )

                OutlinedTextField(
                    value = commentDraft,
                    onValueChange = { commentDraft = it },
                    minLines = 2,
                    maxLines = 4,
                    label = {
                        Text(
                            text = if (highlight.comment.isNullOrBlank()) {
                                strings.addNoteAction
                            } else {
                                strings.editNoteAction
                            }
                        )
                    },
                    placeholder = { Text(text = strings.commentPlaceholder) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.hairline,
                        focusedLabelColor = palette.accent,
                        unfocusedLabelColor = palette.secondaryInk,
                        focusedTextColor = palette.primaryInk,
                        unfocusedTextColor = palette.primaryInk,
                        cursorColor = palette.accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveComment(commentDraft)
                    onDismiss()
                },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                )
            ) {
                Text(text = strings.saveAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = strings.closeAction, color = palette.secondaryInk)
            }
        }
    )
}

@Composable
fun FlagEditorDialog(
    editingFlag: DocumentFlag?,
    pageIndex: Int,
    docType: DocumentType,
    excerpt: String,
    initialColor: AnnotationColor,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onSave: (String, AnnotationColor) -> Unit,
    onDismiss: () -> Unit
) {
    var label by rememberSaveable(editingFlag?.id) {
        mutableStateOf(editingFlag?.label ?: strings.flagPresets.firstOrNull().orEmpty())
    }
    var selectedColor by remember(editingFlag?.id) {
        mutableStateOf(editingFlag?.color ?: initialColor)
    }

    val locationLabel = if (docType == DocumentType.MARKDOWN) {
        strings.matchInSection(pageIndex + 1)
    } else {
        strings.matchOnPage(pageIndex + 1)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.chromeBackground,
        titleContentColor = palette.primaryInk,
        textContentColor = palette.secondaryInk,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Flag,
                contentDescription = null,
                tint = Color(selectedColor.argb),
                modifier = Modifier.size(24.dp)
            )
        },
        title = {
            Text(
                text = if (editingFlag != null) strings.editFlagTitle else strings.addFlagTitle,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 19.sp,
                    color = palette.primaryInk
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = locationLabel,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = palette.accent
                    )
                )

                // Bilingual preset chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    strings.flagPresets.forEach { preset ->
                        val isSelected = label.equals(preset, ignoreCase = true)
                        Surface(
                            onClick = { label = preset },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) palette.accentContainer else palette.elevatedSurface,
                            border = BorderStroke(
                                0.8.dp,
                                if (isSelected) palette.accent else palette.hairline
                            )
                        ) {
                            Text(
                                text = preset,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 12.sp,
                                    color = if (isSelected) palette.onAccentContainer else palette.primaryInk
                                )
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    singleLine = true,
                    placeholder = { Text(text = strings.flagLabelPlaceholder) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.hairline,
                        focusedTextColor = palette.primaryInk,
                        unfocusedTextColor = palette.primaryInk,
                        cursorColor = palette.accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                AnnotationColorPickerRow(
                    selectedColor = selectedColor,
                    palette = palette,
                    strings = strings,
                    onSelectColor = { selectedColor = it }
                )

                if (excerpt.isNotBlank()) {
                    Text(
                        text = "“$excerpt”",
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 12.sp,
                            color = palette.secondaryInk
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label, selectedColor) },
                enabled = label.trim().isNotEmpty(),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                )
            ) {
                Text(text = strings.saveAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = strings.cancelAction, color = palette.secondaryInk)
            }
        }
    )
}

@Composable
fun CommentEditorDialog(
    editingComment: DocumentComment?,
    pageIndex: Int,
    docType: DocumentType,
    excerpt: String,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var body by rememberSaveable(editingComment?.id) {
        mutableStateOf(editingComment?.body.orEmpty())
    }
    val locationLabel = if (docType == DocumentType.MARKDOWN) {
        strings.matchInSection(pageIndex + 1)
    } else {
        strings.matchOnPage(pageIndex + 1)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.chromeBackground,
        titleContentColor = palette.primaryInk,
        textContentColor = palette.secondaryInk,
        icon = {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Comment,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(24.dp)
            )
        },
        title = {
            Text(
                text = if (editingComment != null) strings.editCommentTitle else strings.addCommentTitle,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 19.sp,
                    color = palette.primaryInk
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = locationLabel,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = palette.accent
                    )
                )
                if (excerpt.isNotBlank()) {
                    Text(
                        text = "“$excerpt”",
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 12.sp,
                            color = palette.secondaryInk
                        )
                    )
                }
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    minLines = 3,
                    maxLines = 6,
                    placeholder = { Text(text = strings.commentPlaceholder) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.hairline,
                        focusedTextColor = palette.primaryInk,
                        unfocusedTextColor = palette.primaryInk,
                        cursorColor = palette.accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(body) },
                enabled = body.trim().isNotEmpty(),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                )
            ) {
                Text(text = strings.saveAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = strings.cancelAction, color = palette.secondaryInk)
            }
        }
    )
}

@Composable
fun AnnotatePassageDialog(
    passageText: String,
    pageIndex: Int,
    docType: DocumentType,
    initialColor: AnnotationColor,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onHighlight: (quotedText: String, startChar: Int, endChar: Int, color: AnnotationColor) -> Unit,
    onAddFlag: (excerpt: String) -> Unit,
    onAddComment: (excerpt: String) -> Unit,
    onDismiss: () -> Unit
) {
    val cleanPassage = remember(passageText) { passageText.trim() }
    var useCustomPhrase by remember { mutableStateOf(false) }
    var phraseDraft by remember(cleanPassage) { mutableStateOf(cleanPassage) }
    var selectedColor by remember { mutableStateOf(initialColor) }

    val locationLabel = if (docType == DocumentType.MARKDOWN) {
        strings.matchInSection(pageIndex + 1)
    } else {
        strings.matchOnPage(pageIndex + 1)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.chromeBackground,
        titleContentColor = palette.primaryInk,
        textContentColor = palette.secondaryInk,
        icon = {
            Icon(
                imageVector = Icons.Outlined.BorderColor,
                contentDescription = null,
                tint = Color(selectedColor.argb),
                modifier = Modifier.size(24.dp)
            )
        },
        title = {
            Text(
                text = strings.annotatePassageTitle,
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                    fontSize = 19.sp,
                    color = palette.primaryInk
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = locationLabel,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = palette.accent
                    )
                )

                // Toggle: Entire passage vs Custom phrase
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = { useCustomPhrase = false },
                        shape = RoundedCornerShape(16.dp),
                        color = if (!useCustomPhrase) palette.accentContainer else palette.elevatedSurface,
                        border = BorderStroke(
                            0.8.dp,
                            if (!useCustomPhrase) palette.accent else palette.hairline
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = strings.highlightWholeBlock,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = if (!useCustomPhrase) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 12.sp,
                                color = if (!useCustomPhrase) palette.onAccentContainer else palette.primaryInk
                            )
                        )
                    }
                    Surface(
                        onClick = { useCustomPhrase = true },
                        shape = RoundedCornerShape(16.dp),
                        color = if (useCustomPhrase) palette.accentContainer else palette.elevatedSurface,
                        border = BorderStroke(
                            0.8.dp,
                            if (useCustomPhrase) palette.accent else palette.hairline
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = strings.highlightCustomPhrase,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontWeight = if (useCustomPhrase) FontWeight.SemiBold else FontWeight.Normal,
                                fontSize = 12.sp,
                                color = if (useCustomPhrase) palette.onAccentContainer else palette.primaryInk
                            )
                        )
                    }
                }

                if (useCustomPhrase) {
                    OutlinedTextField(
                        value = phraseDraft,
                        onValueChange = { phraseDraft = it },
                        minLines = 2,
                        maxLines = 4,
                        placeholder = { Text(text = strings.customPhrasePlaceholder) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.hairline,
                            focusedTextColor = palette.primaryInk,
                            unfocusedTextColor = palette.primaryInk,
                            cursorColor = palette.accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(selectedColor.argb).copy(alpha = 0.22f),
                        border = BorderStroke(0.8.dp, Color(selectedColor.argb).copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = cleanPassage,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            style = TextStyle(
                                fontFamily = FontFamily.Serif,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = palette.primaryInk
                            )
                        )
                    }
                }

                AnnotationColorPickerRow(
                    selectedColor = selectedColor,
                    palette = palette,
                    strings = strings,
                    onSelectColor = { selectedColor = it }
                )

                // Quick secondary actions: + Flag / + Comment on this passage
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val excerptForNote = (if (useCustomPhrase) phraseDraft else cleanPassage)
                        .trim()
                        .take(140)
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onAddFlag(excerptForNote)
                        },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(0.8.dp, palette.hairline),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.addFlagAction,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 12.sp,
                                color = palette.primaryInk
                            )
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onAddComment(excerptForNote)
                        },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(0.8.dp, palette.hairline),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Comment,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.addCommentAction,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 12.sp,
                                color = palette.primaryInk
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            val chosen = if (useCustomPhrase) phraseDraft.trim() else cleanPassage
            Button(
                onClick = {
                    val foundStart = cleanPassage.indexOf(chosen, ignoreCase = true)
                    val startChar = if (foundStart >= 0) foundStart else 0
                    val endChar = if (foundStart >= 0) foundStart + chosen.length else chosen.length
                    onHighlight(chosen, startChar, endChar, selectedColor)
                    onDismiss()
                },
                enabled = chosen.isNotEmpty(),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = palette.accent,
                    contentColor = palette.onAccent
                )
            ) {
                Text(text = strings.applyHighlightAction)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = strings.cancelAction, color = palette.secondaryInk)
            }
        }
    )
}

@Composable
internal fun AnnotationColorPickerRow(
    selectedColor: AnnotationColor,
    palette: ReaderPalette,
    strings: ReaderStrings,
    onSelectColor: (AnnotationColor) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnnotationColor.entries.forEach { color ->
            val isSelected = color == selectedColor
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(color.argb))
                    .border(
                        width = if (isSelected) 2.2.dp else 1.dp,
                        color = if (isSelected) palette.primaryInk else palette.hairline,
                        shape = CircleShape
                    )
                    .clickable { onSelectColor(color) },
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = strings.colorLabel(color),
                        tint = Color(0xFF191816),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

