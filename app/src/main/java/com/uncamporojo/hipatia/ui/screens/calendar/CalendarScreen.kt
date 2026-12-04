package com.uncamporojo.hipatia.ui.screens.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.uncamporojo.hipatia.domain.club.ClubCalendarUtils
import com.uncamporojo.hipatia.ui.components.HipatiaCard
import com.uncamporojo.hipatia.ui.components.NoClubEmptyStateCard
import com.uncamporojo.hipatia.ui.mock.HipatiaMockData
import com.uncamporojo.hipatia.ui.model.ClubEventUiModel
import com.uncamporojo.hipatia.ui.model.ClubRole
import com.uncamporojo.hipatia.ui.model.ClubUiActions
import com.uncamporojo.hipatia.ui.theme.HipatiaTheme
import com.uncamporojo.hipatia.ui.theme.ThemeMode
import java.time.LocalDate
import java.time.YearMonth

private val WEEK_DAYS = listOf("L", "M", "X", "J", "V", "S", "D")
private val EVENT_CATEGORIES = listOf("Meta", "Tertulia")

@Composable
fun CalendarScreen(
    hasActiveClub: Boolean,
    events: List<ClubEventUiModel>,
    currentUserRole: ClubRole? = null,
    isSavingClubAction: Boolean = false,
    clubActions: ClubUiActions = ClubUiActions(),
    onJoinOrCreateClubClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!hasActiveClub) {
        NoClubEmptyStateCard(
            sectionTitle = "Sin Calendario de Club activo",
            sectionDescription = "Únete a un club o crea uno nuevo para sincronizar el calendario de metas de capítulos, tertulias y votaciones mensuales.",
            onJoinOrCreateClubClick = onJoinOrCreateClubClick,
            modifier = modifier
        )
        return
    }

    val canManageEvents = currentUserRole == ClubRole.ADMIN || currentUserRole == ClubRole.SUPERVISOR
    var displayedYearMonthIso by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val displayedYearMonth = remember(displayedYearMonthIso) {
        runCatching { YearMonth.parse(displayedYearMonthIso) }.getOrElse { YearMonth.now() }
    }
    val monthGrid = remember(displayedYearMonth) {
        ClubCalendarUtils.buildMonthGrid(displayedYearMonth)
    }

    var selectedDay by rememberSaveable { mutableStateOf<Int?>(null) }
    var isCreateEventOpen by rememberSaveable { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<ClubEventUiModel?>(null) }
    var pendingDeleteEvent by remember { mutableStateOf<ClubEventUiModel?>(null) }

    val monthEvents = remember(events, displayedYearMonth) {
        events.filter { event ->
            val resolvedYm = ClubCalendarUtils.resolveYearMonth(
                yearMonthRaw = event.yearMonth,
                monthLabel = event.monthLabel,
                fallbackYear = displayedYearMonth.year
            )
            resolvedYm == displayedYearMonth
        }.sortedBy { it.dayOfMonth }
    }

    val eventDays = remember(monthEvents, monthGrid.daysInMonth) {
        monthEvents.map { it.dayOfMonth }
            .filter { it in 1..monthGrid.daysInMonth }
            .toSet()
    }

    val displayedEvents = remember(monthEvents, selectedDay) {
        val day = selectedDay
        if (day == null) monthEvents else monthEvents.filter { it.dayOfMonth == day }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = if (canManageEvents) 92.dp else 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Calendario del Club",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Metas de lectura, tertulias y cierres de encuesta sincronizados con el grupo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                ClubCalendarGridCard(
                    monthTitle = monthGrid.title,
                    daysInMonth = monthGrid.daysInMonth,
                    startOffset = monthGrid.startOffsetMondayZero,
                    eventDays = eventDays,
                    selectedDay = selectedDay,
                    canSelectAnyDay = canManageEvents,
                    onPreviousMonth = {
                        displayedYearMonthIso = displayedYearMonth.minusMonths(1).toString()
                        selectedDay = null
                    },
                    onNextMonth = {
                        displayedYearMonthIso = displayedYearMonth.plusMonths(1).toString()
                        selectedDay = null
                    },
                    onDayClick = { day ->
                        selectedDay = if (selectedDay == day) null else day
                    }
                )
            }

            item {
                val monthOnlyName = monthGrid.title.substringBefore(" ")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedDay != null) {
                            "Hitos del día $selectedDay de $monthOnlyName"
                        } else {
                            "Próximos hitos de ${monthGrid.title}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    if (selectedDay != null) {
                        FilterChip(
                            selected = true,
                            onClick = { selectedDay = null },
                            label = { Text("Ver todo el mes") }
                        )
                    }
                }
            }

            if (displayedEvents.isEmpty()) {
                item {
                    HipatiaCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (selectedDay != null) {
                                    "No hay citas programadas para el día $selectedDay"
                                } else {
                                    "Sin eventos programados en ${monthGrid.title}"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (canManageEvents) {
                                    "Pulsa «Nuevo evento» para programar una meta o tertulia del club."
                                } else {
                                    "Usa las flechas < y > para revisar otros meses del club."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(displayedEvents, key = { it.id }) { event ->
                    CalendarEventCard(
                        event = event,
                        canManageEvents = canManageEvents,
                        isSaving = isSavingClubAction,
                        onEditClick = { editingEvent = event },
                        onDeleteClick = { pendingDeleteEvent = event }
                    )
                }
            }
        }

        if (canManageEvents) {
            ExtendedFloatingActionButton(
                onClick = {
                    if (!isSavingClubAction) {
                        isCreateEventOpen = true
                    }
                },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null
                    )
                },
                text = { Text("Nuevo evento") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            )
        }
    }

    if (isCreateEventOpen) {
        val defaultDay = selectedDay ?: if (displayedYearMonth == YearMonth.now()) {
            LocalDate.now().dayOfMonth
        } else {
            1
        }
        ClubEventEditorDialog(
            dialogTitle = "Nuevo evento del club",
            confirmLabel = "Crear evento",
            initialYearMonth = displayedYearMonth,
            initialDay = defaultDay,
            isSaving = isSavingClubAction,
            onDismiss = { isCreateEventOpen = false },
            onConfirm = { ym, day, title, description, timeLabel, category ->
                clubActions.onCreateClubEvent(
                    ym.toString(),
                    day,
                    title,
                    description,
                    timeLabel,
                    category
                )
                displayedYearMonthIso = ym.toString()
                selectedDay = null
                isCreateEventOpen = false
            }
        )
    }

    editingEvent?.let { target ->
        val initialYm = remember(target.id, target.yearMonth, target.monthLabel, displayedYearMonth) {
            ClubCalendarUtils.resolveYearMonth(
                yearMonthRaw = target.yearMonth,
                monthLabel = target.monthLabel,
                fallbackYear = displayedYearMonth.year
            )
        }
        ClubEventEditorDialog(
            dialogTitle = "Editar evento",
            confirmLabel = "Guardar cambios",
            initialYearMonth = initialYm,
            initialDay = target.dayOfMonth,
            initialTitle = target.title,
            initialDescription = target.description,
            initialTimeLabel = target.timeLabel,
            initialCategory = target.categoryLabel.takeIf { it in EVENT_CATEGORIES } ?: "Tertulia",
            isSaving = isSavingClubAction,
            onDismiss = { editingEvent = null },
            onConfirm = { ym, day, title, description, timeLabel, category ->
                clubActions.onUpdateClubEvent(
                    target.id,
                    ym.toString(),
                    day,
                    title,
                    description,
                    timeLabel,
                    category
                )
                displayedYearMonthIso = ym.toString()
                selectedDay = null
                editingEvent = null
            }
        )
    }

    pendingDeleteEvent?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!isSavingClubAction) pendingDeleteEvent = null },
            title = { Text("Eliminar evento") },
            text = {
                Text("¿Seguro que quieres eliminar «${target.title}» del calendario del club?")
            },
            confirmButton = {
                Button(
                    enabled = !isSavingClubAction,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        clubActions.onDeleteClubEvent(target.id)
                        pendingDeleteEvent = null
                    }
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(enabled = !isSavingClubAction, onClick = { pendingDeleteEvent = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun ClubCalendarGridCard(
    monthTitle: String,
    daysInMonth: Int,
    startOffset: Int,
    eventDays: Set<Int>,
    selectedDay: Int?,
    canSelectAnyDay: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayClick: (Int) -> Unit
) {
    HipatiaCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onPreviousMonth) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                            contentDescription = "Mes anterior",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.Event,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = monthTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onNextMonth) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = "Mes siguiente",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "${eventDays.size} citas",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                WEEK_DAYS.forEach { dayLabel ->
                    Text(
                        text = dayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val totalCells = startOffset + daysInMonth
            val rows = (totalCells + 6) / 7

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (col in 0 until 7) {
                            val cellIndex = row * 7 + col
                            val dayNumber = cellIndex - startOffset + 1
                            if (dayNumber in 1..daysInMonth) {
                                val hasEvent = dayNumber in eventDays
                                val isSelected = selectedDay == dayNumber

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable(enabled = hasEvent || canSelectAnyDay) {
                                                onDayClick(dayNumber)
                                            },
                                        shape = CircleShape,
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.primary
                                            hasEvent -> MaterialTheme.colorScheme.primaryContainer
                                            else -> MaterialTheme.colorScheme.surface
                                        },
                                        border = if (hasEvent && !isSelected) {
                                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                        } else {
                                            null
                                        }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = dayNumber.toString(),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (hasEvent) FontWeight.Bold else FontWeight.Normal,
                                                color = when {
                                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                                    hasEvent -> MaterialTheme.colorScheme.onPrimaryContainer
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        }
                                    }
                                }
                            } else {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarEventCard(
    event: ClubEventUiModel,
    canManageEvents: Boolean,
    isSaving: Boolean,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    HipatiaCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                modifier = Modifier.size(56.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = event.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = event.monthLabel.take(3).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = event.categoryLabel.ifBlank { "Tertulia" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                    if (canManageEvents) {
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                enabled = !isSaving,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = "Opciones del evento",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Editar evento") },
                                    onClick = {
                                        menuExpanded = false
                                        onEditClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Eliminar evento",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onDeleteClick()
                                    }
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (event.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = event.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (event.timeLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = event.timeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClubEventEditorDialog(
    dialogTitle: String,
    confirmLabel: String,
    initialYearMonth: YearMonth,
    initialDay: Int,
    initialTitle: String = "",
    initialDescription: String = "",
    initialTimeLabel: String = "",
    initialCategory: String = EVENT_CATEGORIES.first(),
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        yearMonth: YearMonth,
        dayOfMonth: Int,
        title: String,
        description: String,
        timeLabel: String,
        categoryLabel: String
    ) -> Unit
) {
    var yearMonthIso by rememberSaveable(initialYearMonth.toString()) {
        mutableStateOf(initialYearMonth.toString())
    }
    val currentYm = remember(yearMonthIso) {
        runCatching { YearMonth.parse(yearMonthIso) }.getOrElse { initialYearMonth }
    }
    val monthTitle = remember(currentYm) { ClubCalendarUtils.buildMonthGrid(currentYm).title }
    val maxDay = currentYm.lengthOfMonth()

    var dayInput by rememberSaveable(initialDay) {
        mutableStateOf(initialDay.coerceIn(1, maxDay).toString())
    }
    var title by rememberSaveable(initialTitle) { mutableStateOf(initialTitle) }
    var description by rememberSaveable(initialDescription) { mutableStateOf(initialDescription) }
    var timeLabel by rememberSaveable(initialTimeLabel) { mutableStateOf(initialTimeLabel) }
    var category by rememberSaveable(initialCategory) { mutableStateOf(initialCategory) }

    val parsedDay = dayInput.trim().toIntOrNull()
    val isDayValid = parsedDay != null && parsedDay in 1..maxDay
    val isTitleValid = title.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Tipo de hito",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(EVENT_CATEGORIES) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = {
                            yearMonthIso = currentYm.minusMonths(1).toString()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                            contentDescription = "Mes anterior"
                        )
                    }
                    Text(
                        text = monthTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = {
                            yearMonthIso = currentYm.plusMonths(1).toString()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = "Mes siguiente"
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dayInput,
                        onValueChange = { raw ->
                            dayInput = raw.filter { it.isDigit() }.take(2)
                        },
                        label = { Text("Día (1–$maxDay)") },
                        isError = !isDayValid,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.42f)
                    )
                    OutlinedTextField(
                        value = timeLabel,
                        onValueChange = { timeLabel = it },
                        label = { Text("Hora (ej. 19:30 h)") },
                        singleLine = true,
                        modifier = Modifier.weight(0.58f)
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título del evento") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Descripción o detalles (opcional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = isDayValid && isTitleValid && !isSaving,
                onClick = {
                    val safeDay = (parsedDay ?: 1).coerceIn(1, maxDay)
                    onConfirm(
                        currentYm,
                        safeDay,
                        title.trim(),
                        description.trim(),
                        timeLabel.trim(),
                        category
                    )
                }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun CalendarScreenPreview() {
    HipatiaTheme(themeMode = ThemeMode.LIGHT_PAPYRUS) {
        CalendarScreen(
            hasActiveClub = true,
            events = HipatiaMockData.clubEvents
        )
    }
}
