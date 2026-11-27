package com.gamecollection.games.vocab

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cqc.ui.theme.CiyiColors
import com.gamecollection.R
import com.gamecollection.ui.GameType

internal enum class WordbookMenu { BOOKS, GAMES }

@Composable
internal fun WordbookTopBar(onSearch: () -> Unit, onGames: () -> Unit, onSettings: () -> Unit) {
    val p = CiyiColors
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(painterResource(R.drawable.mizu_fish), contentDescription = null, modifier = Modifier.size(36.dp))
        Spacer(Modifier.width(10.dp))
        Text("单词本", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold)
        GlassPanel(shape = CircleShape, elevation = 4) {
            Row(Modifier.padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                HomeIcon(Icons.Default.Search, "查词", onSearch)
                Box(Modifier.size(46.dp).clip(CircleShape).softPress(onClick = onGames)
                    .semantics { contentDescription = "游戏" }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(18.dp)) {
                        val tile = size.width * 0.39f
                        val step = size.width - tile
                        for (r in 0..1) for (c in 0..1) {
                            drawRoundRect(p.accent, Offset(c * step, r * step), Size(tile, tile), CornerRadius(tile * 0.32f))
                        }
                    }
                }
                HomeIcon(Icons.Default.Settings, "设置", onSettings)
            }
        }
    }
}

@Composable
private fun HomeIcon(icon: ImageVector, label: String, action: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).softPress(onClick = action)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = CiyiColors.accent, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun BookToolbar(
    book: String, practice: Boolean, summary: String, onBooks: () -> Unit,
    onPractice: (Boolean) -> Unit, onImport: () -> Unit, onSync: () -> Unit
) {
    val p = CiyiColors
    GlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(25.dp), elevation = 7) {
        Column(Modifier.fillMaxWidth().padding(start = 9.dp, end = 6.dp, top = 3.dp, bottom = 9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(16.dp))
                    .softPress(onClick = onBooks).semantics { contentDescription = "切换词本，当前为 " + book }
                    .padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Two lines make long custom book names usable without squeezing the controls.
                    Text(book, Modifier.weight(1f, fill = false), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(2.dp))
                    Icon(Icons.Default.ArrowDropDown, null, tint = p.quiet, modifier = Modifier.size(20.dp))
                }
                HomeIcon(Icons.Default.Add, "导入词库", onImport)
                Text("云同步", Modifier.clip(CircleShape).softPress(onClick = onSync)
                    .padding(horizontal = 10.dp, vertical = 13.dp), color = p.accent,
                    style = MaterialTheme.typography.labelLarge)
            }
            Row(Modifier.fillMaxWidth().padding(start = 5.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Segments("词条", "练习", practice, onPractice)
                Spacer(Modifier.width(12.dp))
                Text(summary, Modifier.weight(1f), color = p.quiet, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
    }
}

@Composable
private fun Segments(
    first: String, second: String, chooseSecond: Boolean, onChange: (Boolean) -> Unit,
    width: Dp = 118.dp
) {
    val p = CiyiColors
    val textScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    BoxWithConstraints(Modifier.width(width * textScale).clip(CircleShape).background(p.subtle)) {
        val travel = maxWidth / 2
        val marker by animateDpAsState(if (chooseSecond) travel else 0.dp,
            spring(dampingRatio = 0.88f, stiffness = 540f), label = "segment")
        Box(Modifier.matchParentSize()) {
            Box(Modifier.offset(x = marker).width(travel).fillMaxHeight().padding(3.dp)
                .background(p.card, CircleShape).border(0.5.dp, p.line, CircleShape))
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            listOf(first, second).forEachIndexed { index, text ->
                Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 34.dp).clip(CircleShape)
                    .softPress(role = Role.Tab, onClick = { onChange(index == 1) })
                    .padding(horizontal = 8.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                    Text(text, color = if ((index == 1) == chooseSecond) p.ink else p.quiet,
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun LookupBar(query: String, allBooks: Boolean, onText: (String) -> Unit,
    onScope: (Boolean) -> Unit, onClose: () -> Unit) {
    val p = CiyiColors
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focus.requestFocus()
        withFrameNanos { }
        keyboard?.show()
    }
    GlassPanel(Modifier.fillMaxWidth(), RoundedCornerShape(23.dp), elevation = 5) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Search, null, tint = p.quiet, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                BasicTextField(query, onText, Modifier.weight(1f).focusRequester(focus)
                    .semantics { contentDescription = "搜索单词或释义" },
                    singleLine = true, textStyle = TextStyle(color = p.ink, fontSize = MaterialTheme.typography.bodyLarge.fontSize),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(p.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    decorationBox = { content ->
                        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                            if (query.isEmpty()) Text("搜索单词或释义", color = p.quiet, style = MaterialTheme.typography.bodyMedium)
                            content()
                        }
                    })
                if (query.isNotEmpty()) HomeIcon(Icons.Default.Close, "清除搜索") { onText("") }
                Text("完成", Modifier.clip(CircleShape).softPress { keyboard?.hide(); onClose() }
                    .padding(horizontal = 7.dp, vertical = 11.dp), color = p.accent, style = MaterialTheme.typography.labelLarge)
            }
            Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Segments("当前词本", "全部词库", allBooks, onScope, width = 174.dp)
            }
        }
    }
}

@Composable
internal fun WordbookOverlay(
    menu: WordbookMenu, open: Boolean, books: List<Pair<String, String>>, selectedBook: String,
    onDismiss: () -> Unit, onBook: (String) -> Unit, onGame: (GameType) -> Unit
) {
    val p = CiyiColors
    BackHandler(open, onBack = onDismiss)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val maxPanelHeight = (maxHeight - 74.dp).coerceAtLeast(80.dp)
        val gameMenu = menu == WordbookMenu.GAMES
        val origin = TransformOrigin(if (gameMenu) 0.81f else 0.15f, 0f)
        AnimatedVisibility(open, enter = fadeIn(tween(180)), exit = fadeOut(tween(150))) {
            Box(Modifier.fillMaxSize().background(p.ink.copy(alpha = 0.065f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
                    onClickLabel = "关闭菜单", onClick = onDismiss))
        }
        AnimatedVisibility(
            visible = open,
            modifier = Modifier.align(if (gameMenu) Alignment.TopEnd else Alignment.TopStart)
                .padding(start = 17.dp, end = 17.dp, top = 60.dp),
            enter = scaleIn(spring(dampingRatio = 0.82f, stiffness = 490f), initialScale = 0.90f,
                transformOrigin = origin) +
                slideInVertically(spring(dampingRatio = 0.86f, stiffness = 520f)) { -it / 12 } + fadeIn(tween(160)),
            exit = scaleOut(tween(155), targetScale = 0.94f, transformOrigin = origin) +
                fadeOut(tween(150))
        ) {
            GlassPanel(
                Modifier.widthIn(max = 310.dp).fillMaxWidth(0.88f).heightIn(max = maxPanelHeight)
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
                RoundedCornerShape(29.dp), elevation = 22
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(10.dp)) {
                    Text(if (menu == WordbookMenu.GAMES) "游戏" else "选择词本",
                        Modifier.padding(start = 11.dp, top = 5.dp, bottom = 9.dp),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (menu == WordbookMenu.GAMES) {
                        GameGroup(listOf(GameType.CHESS to "♞", GameType.GOMOKU to "●"), onGame)
                        Spacer(Modifier.height(7.dp))
                        GameGroup(listOf(GameType.NUM_PUZZLE to "▦", GameType.SUDOKU to "9",
                            GameType.SCHULTE to null, GameType.TETRIS to "▟"), onGame)
                    } else {
                        Column(Modifier.clip(RoundedCornerShape(19.dp)).background(p.card.copy(alpha = 0.52f))) {
                            books.forEachIndexed { index, (id, label) ->
                                if (index > 0) Spacer(Modifier.padding(horizontal = 12.dp).height(0.5.dp)
                                    .fillMaxWidth().background(p.line))
                                Row(Modifier.fillMaxWidth().softPress { onBook(id) }
                                    .padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    if (id == selectedBook) Icon(Icons.Default.Check, contentDescription = "当前词本",
                                        tint = p.accent, modifier = Modifier.size(18.dp))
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
private fun GameGroup(games: List<Pair<GameType, String?>>, onGame: (GameType) -> Unit) {
    val p = CiyiColors
    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(p.card.copy(alpha = 0.65f))) {
        games.forEachIndexed { index, (game, mark) ->
            if (index > 0) Spacer(Modifier.padding(start = 52.dp, end = 10.dp).height(0.5.dp)
                .fillMaxWidth().background(p.line))
            Row(Modifier.fillMaxWidth().heightIn(min = 47.dp).softPress { onGame(game) }
                .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(33.dp).background(p.subtle, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    if (mark == null) EyeMark(p.accent)
                    else Text(mark, color = p.accent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(10.dp))
                Text(game.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = p.quiet, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun EyeMark(color: Color) {
    Canvas(Modifier.size(width = 21.dp, height = 15.dp)) {
        val w = size.width
        val h = size.height
        val outline = Path().apply {
            moveTo(w * 0.07f, h * 0.5f)
            cubicTo(w * 0.29f, h * 0.04f, w * 0.71f, h * 0.04f, w * 0.93f, h * 0.5f)
            cubicTo(w * 0.71f, h * 0.96f, w * 0.29f, h * 0.96f, w * 0.07f, h * 0.5f)
            close()
        }
        drawPath(outline, color, style = Stroke(1.45.dp.toPx()))
        drawCircle(color, radius = h * 0.15f)
    }
}

@Composable
private fun GlassPanel(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape, elevation: Int,
    content: @Composable () -> Unit) {
    val p = CiyiColors
    val light = p.page.luminance() > 0.48f
    val shine = Color.White.copy(alpha = if (light) 0.78f else 0.16f)
    val outline = Brush.linearGradient(listOf(shine, p.line.copy(alpha = 0.72f), shine.copy(alpha = 0.49f)))
    Box(modifier.shadow(elevation.dp, shape, ambientColor = p.ink.copy(alpha = 0.10f),
        spotColor = p.ink.copy(alpha = 0.24f)).clip(shape)
        .background(Brush.linearGradient(listOf(p.card.copy(alpha = 0.97f), p.surface.copy(alpha = 0.84f), p.wash.copy(alpha = 0.92f))))
        .border(BorderStroke(1.dp, outline), shape)) {
        content()
    }
}

@Composable
internal fun WordRows(words: List<Word>, state: LazyListState, inset: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier, showSource: Boolean = false) {
    val p = CiyiColors
    LazyColumn(modifier, state = state, contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = inset, bottom = 32.dp)) {
        itemsIndexed(words) { index, word ->
            val shape = when {
                words.size == 1 -> RoundedCornerShape(19.dp)
                index == 0 -> RoundedCornerShape(topStart = 19.dp, topEnd = 19.dp)
                index == words.lastIndex -> RoundedCornerShape(bottomStart = 19.dp, bottomEnd = 19.dp)
                else -> RoundedCornerShape(0.dp)
            }
            Column(Modifier.fillMaxWidth().clip(shape).background(p.card.copy(alpha = 0.84f))) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(word.word, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                        if (showSource) {
                            val label = when (word.source) {
                                "CET4" -> "四级"
                                "CET6" -> "六级"
                                "KAOYAN" -> "考研"
                                "Firebase" -> "云端"
                                else -> word.source
                            }
                            Text(label, color = p.quiet, style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                    if (word.definition.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(word.definition, color = p.quiet, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (index != words.lastIndex) Spacer(Modifier.padding(horizontal = 16.dp).fillMaxWidth()
                    .height(0.5.dp).background(p.line))
            }
        }
    }
}


@Composable
internal fun Modifier.softPress(role: Role = Role.Button, enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val tone = CiyiColors.accent
    val feedback = animateFloatAsState(if (pressed) 0.11f else 0f,
        tween(if (pressed) 90 else 175, easing = FastOutSlowInEasing), label = "press highlight")
    return clickable(interactionSource = interactions, indication = null, role = role, enabled = enabled, onClick = onClick)
        .drawWithContent {
            drawRect(tone.copy(alpha = feedback.value))
            drawContent()
        }
}
