package com.simplepdf.reader.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.simplepdf.reader.model.DocumentType
import com.simplepdf.reader.model.SearchMatch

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
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${strings.firstPage} (1)",
                                style = TextStyle(fontSize = 12.sp, color = palette.primaryInk)
                            )
                        }
                        OutlinedButton(
                            onClick = { onJumpToPageZeroBased(safeTotal - 1) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, palette.hairline),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "${strings.lastPage} ($safeTotal)",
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
