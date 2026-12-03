package com.swimanalysis.app.ui.screen

import android.content.Context
import android.content.Intent
import android.graphics.DashPathEffect
import android.graphics.Paint

import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.swimanalysis.app.data.api.AgentApi
import com.swimanalysis.app.data.model.SwimCompareRecord
import com.swimanalysis.app.data.model.SwimCompareResponse
import com.swimanalysis.app.data.model.SwimCompareSwimmer
import com.swimanalysis.app.data.model.SwimRecordCreateRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class SwimCompareUiState(
    val loading: Boolean = true,
    val error: String = "",
    val data: SwimCompareResponse? = null,
    val selectedEvent: String = "",
    val detailSwimmer: String = "于子迪",
    val exporting: Boolean = false,
    val exportedFile: File? = null,
    val saving: Boolean = false,
    val message: String = ""
)

@HiltViewModel
class SwimCompareViewModel @Inject constructor(
    private val api: AgentApi,
    @ApplicationContext private val appContext: Context
) : ViewModel() {

    private val _state = MutableStateFlow(SwimCompareUiState())
    val state: StateFlow<SwimCompareUiState> = _state

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = "")
            try {
                val data = api.getSwimCompare()
                val selected = _state.value.selectedEvent
                _state.value = _state.value.copy(
                    loading = false,
                    data = data,
                    selectedEvent = if (selected.isNotEmpty() && data.events.contains(selected)) {
                        selected
                    } else {
                        data.events.firstOrNull() ?: ""
                    }
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    loading = false,
                    error = "加载失败：${e.message ?: "网络错误"}"
                )
            }
        }
    }

    fun selectEvent(event: String) {
        _state.value = _state.value.copy(selectedEvent = event)
    }

    fun selectDetailSwimmer(name: String) {
        _state.value = _state.value.copy(detailSwimmer = name)
    }

    fun addRecord(request: SwimRecordCreateRequest, onDone: () -> Unit) {
        viewModelScope.launch {
            _state.value = _state.value.copy(saving = true)
            try {
                api.addSwimRecord(request)
                _state.value = _state.value.copy(saving = false, message = "成绩已保存")
                onDone()
                refresh()
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    saving = false,
                    message = "保存失败：${e.message ?: "网络错误"}"
                )
            }
        }
    }

    fun exportPdf(print: Boolean) {
        if (_state.value.exporting) return
        viewModelScope.launch {
            _state.value = _state.value.copy(exporting = true)
            try {
                val file = withContext(Dispatchers.IO) {
                    val body = api.downloadSwimComparePdf(_state.value.selectedEvent)
                    val dir = File(appContext.cacheDir, "exports").apply { mkdirs() }
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val target = File(dir, "swim_compare_$stamp.pdf")
                    body.byteStream().use { input ->
                        FileOutputStream(target).use { output -> input.copyTo(output) }
                    }
                    target
                }
                if (print) {
                    printPdf(appContext, file)
                    _state.value = _state.value.copy(exporting = false, message = "已调起系统打印")
                } else {
                    _state.value = _state.value.copy(exporting = false, exportedFile = file)
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    exporting = false,
                    message = "导出失败：${e.message ?: "网络错误"}"
                )
            }
        }
    }

    fun clearExported() {
        _state.value = _state.value.copy(exportedFile = null)
    }

    fun consumeMessage() {
        _state.value = _state.value.copy(message = "")
    }
}

private fun printPdf(context: Context, file: File) {
    val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    manager.print("游泳成绩对比", SwimPdfPrintAdapter(file), null)
}

private fun sharePdf(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享成绩对比PDF"))
}

class SwimPdfPrintAdapter(private val file: File) : PrintDocumentAdapter() {
    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback?,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback?.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder(file.name)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .build()
        callback?.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback?
    ) {
        try {
            FileInputStream(file).use { input ->
                FileOutputStream(destination?.fileDescriptor).use { output ->
                    input.copyTo(output)
                }
            }
            callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback?.onWriteFailed(e.message)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwimCompareScreen(viewModel: SwimCompareViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        if (state.message.isNotEmpty()) {
            snackbarHostState.showSnackbar(state.message)
            viewModel.consumeMessage()
        }
    }
    LaunchedEffect(state.exportedFile) {
        val file = state.exportedFile ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = "PDF已导出：${file.name}",
            actionLabel = "分享",
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) {
            sharePdf(context, file)
        }
        viewModel.clearExported()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("成绩对比") },
                actions = {
                    IconButton(onClick = { viewModel.refresh() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "刷新")
                    }
                    IconButton(
                        onClick = { viewModel.exportPdf(print = false) },
                        enabled = !state.exporting
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = "导出PDF")
                    }
                    IconButton(
                        onClick = { viewModel.exportPdf(print = true) },
                        enabled = !state.exporting
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = "打印")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("录成绩") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        val data = state.data
        when {
            state.loading && data == null -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }
            }
            data == null -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(state.error.ifEmpty { "暂无数据" })
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { viewModel.refresh() }) { Text("重试") }
                }
            }
            else -> {
                val eventRecords = data.records.filter { it.event == state.selectedEvent }
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { SwimmerCardsRow(data.swimmers, data.records) }
                    if (data.events.isNotEmpty()) {
                        item {
                            EventChips(
                                events = data.events,
                                selected = state.selectedEvent,
                                onSelect = { viewModel.selectEvent(it) }
                            )
                        }
                        item {
                            CompareChartCard(
                                event = state.selectedEvent,
                                records = eventRecords,
                                swimmers = data.swimmers
                            )
                        }
                    } else {
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "还没有成绩数据，点右下角「录成绩」开始记录于子迪和杨涴婷的成绩。",
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    }
                    item {
                        SwimRecordDetailCard(
                            swimmers = listOf("于子迪", "杨涴婷"),
                            selected = state.detailSwimmer,
                            onSelect = { viewModel.selectDetailSwimmer(it) },
                            records = data.records.filter { it.swimmer == state.detailSwimmer }
                        )
                    }
                    if (state.exporting) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("正在生成PDF…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddSwimRecordDialog(
            saving = state.saving,
            defaultSwimmer = state.detailSwimmer,
            onDismiss = { showAddDialog = false },
            onSave = { request ->
                viewModel.addRecord(request) { showAddDialog = false }
            }
        )
    }
}

@Composable
private fun SwimmerCardsRow(swimmers: List<SwimCompareSwimmer>, records: List<SwimCompareRecord>) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        swimmers.forEach { swimmer ->
            val tint = runCatching {
                Color(android.graphics.Color.parseColor(swimmer.color))
            }.getOrDefault(Color(0xFF1A73E8))
            val count = records.count { it.swimmer == swimmer.name }
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = tint.copy(alpha = 0.08f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(tint, CircleShape)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(swimmer.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        swimmer.currentAgeLabel.ifEmpty { "年龄未知" },
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = tint
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "出生 ${swimmer.birthDate.ifEmpty { "未知" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF6B7280)
                    )
                    Text(
                        "成绩 $count 条",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF6B7280)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventChips(events: List<String>, selected: String, onSelect: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(events) { event ->
            FilterChip(
                selected = event == selected,
                onClick = { onSelect(event) },
                label = { Text(event) }
            )
        }
    }
}

@Composable
private fun CompareChartCard(
    event: String,
    records: List<SwimCompareRecord>,
    swimmers: List<SwimCompareSwimmer>
) {
    val colorMap = remember(swimmers) {
        swimmers.associate { swimmer ->
            swimmer.name to runCatching {
                Color(android.graphics.Color.parseColor(swimmer.color))
            }.getOrDefault(Color(0xFF1A73E8))
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "$event · 同龄对比",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f)
                )
                swimmers.forEach { swimmer ->
                    val color = colorMap[swimmer.name] ?: Color(0xFF1A73E8)
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(color, CircleShape)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        swimmer.name,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF6B7280)
                    )
                    Spacer(Modifier.width(12.dp))
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                "横轴=比赛当天年龄（到月）　纵轴=成绩（秒，越靠上越快）　实心=比赛 空心=训练",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF9CA3AF)
            )
            Spacer(Modifier.height(10.dp))
            CompareChart(records = records, swimmers = swimmers)
            Spacer(Modifier.height(10.dp))
            swimmers.forEach { swimmer ->
                val best = records.filter {
                    it.swimmer == swimmer.name && it.resultSeconds != null
                }.minByOrNull { it.resultSeconds!! }
                val color = colorMap[swimmer.name] ?: Color(0xFF1A73E8)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(color, CircleShape)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (best == null) "${swimmer.name}：暂无该项目成绩"
                        else "${swimmer.name}最快 ${best.result}" +
                            "（${best.ageLabel.ifEmpty { "年龄未知" }} · ${best.category}）",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun CompareChart(records: List<SwimCompareRecord>, swimmers: List<SwimCompareSwimmer>) {
    val series = remember(records) {
        records.filter { it.ageMonths != null && it.resultSeconds != null }
            .groupBy { it.swimmer }
            .mapValues { (_, list) -> list.sortedBy { it.ageMonths } }
    }
    if (series.isEmpty()) {
        Text(
            "暂无可绘制的数据（需要同时填写比赛日期和成绩）",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF6B7280)
        )
        return
    }
    val colorMap = swimmers.associate { swimmer ->
        swimmer.name to runCatching {
            Color(android.graphics.Color.parseColor(swimmer.color))
        }.getOrDefault(Color(0xFF1A73E8))
    }
    val ywt = swimmers.firstOrNull { it.name == "杨涴婷" }
    val ywtMonths = ywt?.currentAgeMonths
    val ywtLabel = ywt?.currentAgeLabel ?: ""
    val resultCount = remember(records) { records.groupingBy { it.result }.eachCount() }
    val labelColor = 0xFF6B7280.toInt()
    val gridColor = Color(0xFFE9EDF3)

    Canvas(modifier = Modifier.fillMaxWidth().height(250.dp)) {
        val leftPad = 54.dp.toPx()
        val rightPad = 16.dp.toPx()
        val topPad = 30.dp.toPx()
        val bottomPad = 34.dp.toPx()
        val plotWidth = size.width - leftPad - rightPad
        val plotHeight = size.height - topPad - bottomPad
        if (plotWidth <= 0 || plotHeight <= 0) return@Canvas

        val allPoints = series.values.flatten()
        val months = allPoints.map { it.ageMonths!! }
        val seconds = allPoints.map { it.resultSeconds!! }
        var xMin = months.min().toFloat()
        var xMax = months.max().toFloat()
        if (ywtMonths != null) {
            if (ywtMonths < xMin) xMin = ywtMonths.toFloat()
            if (ywtMonths > xMax) xMax = ywtMonths.toFloat()
        }
        if (xMax == xMin) {
            xMin -= 1f
            xMax += 1f
        }
        val rawMin = seconds.min().toFloat()
        val rawMax = seconds.max().toFloat()
        val pad = ((rawMax - rawMin) * 0.18f).takeIf { it > 0f } ?: 1f
        val yMin = rawMin - pad
        val yMax = rawMax + pad

        fun px(month: Int): Float =
            leftPad + (month - xMin) / (xMax - xMin) * plotWidth

        fun py(value: Double): Float =
            topPad + (1f - (value.toFloat() - yMin) / (yMax - yMin)) * plotHeight

        val yLabelPaint = Paint().apply {
            color = labelColor
            textSize = 9.sp.toPx()
            textAlign = Paint.Align.RIGHT
        }
        val xLabelPaint = Paint().apply {
            color = labelColor
            textSize = 9.sp.toPx()
            textAlign = Paint.Align.CENTER
        }

        val valuePaint = Paint().apply {
            textSize = 7.5.sp.toPx()
            textAlign = Paint.Align.CENTER
        }

        for (i in 0..4) {
            val value = yMin + (yMax - yMin) * i / 4
            val y = py(value.toDouble())
            drawLine(gridColor, Offset(leftPad, y), Offset(size.width - rightPad, y), 1f)
            drawContext.canvas.nativeCanvas.drawText(
                formatSecondsLabel(value.toDouble()),
                leftPad - 6.dp.toPx(),
                y + 3.dp.toPx(),
                yLabelPaint
            )
        }
        drawLine(
            Color(0xFF94A3B8),
            Offset(leftPad, topPad),
            Offset(leftPad, size.height - bottomPad),
            1.5f
        )
        drawLine(
            Color(0xFF94A3B8),
            Offset(leftPad, size.height - bottomPad),
            Offset(size.width - rightPad, size.height - bottomPad),
            1.5f
        )

        if (ywtMonths != null) {
            val vx = px(ywtMonths)
            val dashPaint = Paint().apply {
                color = Color(0xFFE91E63).toArgb()
                strokeWidth = 1.5.dp.toPx()
                pathEffect = DashPathEffect(floatArrayOf(7f, 6f), 0f)
            }
            drawContext.canvas.nativeCanvas.drawLine(
                vx, topPad, vx, size.height - bottomPad, dashPaint
            )
            val markPaint = Paint().apply {
                color = Color(0xFFE91E63).toArgb()
                textSize = 8.sp.toPx()
            }
            val markText = "杨涴婷现在 $ywtLabel"
            val tw = markPaint.measureText(markText)
            val fm = markPaint.fontMetrics
            val th = fm.descent - fm.ascent
            val padX = 4.dp.toPx()
            val padY = 1.5.dp.toPx()
            val alignRight = vx + tw / 2 > size.width - rightPad
            val tx = if (alignRight) vx - tw / 2 - 4.dp.toPx() else vx + 4.dp.toPx()
            markPaint.textAlign = if (alignRight) Paint.Align.RIGHT else Paint.Align.LEFT
            val baseline = 12.dp.toPx()
            drawRoundRect(
                Color.White.copy(alpha = 0.92f),
                topLeft = Offset(tx - padX, baseline + fm.ascent - padY),
                size = Size(tw + padX * 2, th + padY * 2),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
            drawContext.canvas.nativeCanvas.drawText(markText, tx, baseline, markPaint)
        }

        val tickMonths = months.distinct().sorted()
        val minLabelGap = 6.dp.toPx()
        var lastLabelRight = Float.NEGATIVE_INFINITY
        tickMonths.forEachIndexed { index, month ->
            val label = formatAgeLabel(month)
            val labelWidth = xLabelPaint.measureText(label)
            val x = px(month)
            if (index == 0 || x - labelWidth / 2 > lastLabelRight + minLabelGap) {
                drawLine(
                    Color(0xFF94A3B8),
                    Offset(x, size.height - bottomPad),
                    Offset(x, size.height - bottomPad + 4.dp.toPx()),
                    1f
                )
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    x,
                    size.height - bottomPad + 16.dp.toPx(),
                    xLabelPaint
                )
                lastLabelRight = x + labelWidth / 2
            }
        }

        series.forEach { (name, points) ->
            val color = colorMap[name] ?: Color(0xFF1A73E8)
            valuePaint.color = color.toArgb()
            val jitter = points.groupBy { it.ageMonths }
                .flatMap { (_, group) ->
                    group.mapIndexed { i, record ->
                        record.id to if (group.size > 1) {
                            (i - (group.size - 1) / 2f) * 7.dp.toPx()
                        } else {
                            0f
                        }
                    }
                }.toMap()
            fun jx(record: SwimCompareRecord): Float =
                px(record.ageMonths!!) + (jitter[record.id] ?: 0f)

            points.zipWithNext().forEach { (a, b) ->
                drawLine(
                    color,
                    Offset(jx(a), py(a.resultSeconds!!)),
                    Offset(jx(b), py(b.resultSeconds!!)),
                    2.5f
                )
            }
            points.forEach { point ->
                val center = Offset(jx(point), py(point.resultSeconds!!))
                if (point.category == "比赛") {
                    drawCircle(Color.White, radius = 6.dp.toPx(), center = center)
                    drawCircle(color, radius = 4.dp.toPx(), center = center)
                } else {
                    drawCircle(
                        color,
                        radius = 4.dp.toPx(),
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
                val label = if ((resultCount[point.result] ?: 1) > 1) {
                    val d = point.raceDate
                    "${point.result}·${if (d.length >= 10) d.substring(5) else d}"
                } else {
                    point.result
                }
                val labelWidth = valuePaint.measureText(label)
                val fm = valuePaint.fontMetrics
                val labelHeight = fm.descent - fm.ascent
                drawRoundRect(
                    Color.White.copy(alpha = 0.9f),
                    topLeft = Offset(
                        center.x - labelWidth / 2 - 4.dp.toPx(),
                        center.y - 8.dp.toPx() - labelHeight
                    ),
                    size = Size(labelWidth + 8.dp.toPx(), labelHeight + 3.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    center.x,
                    center.y - 7.dp.toPx(),
                    valuePaint
                )
            }
        }

    }
}

private fun formatSecondsLabel(value: Double): String {
    return if (value >= 60) {
        val minutes = (value / 60).toInt()
        String.format(Locale.US, "%d:%04.1f", minutes, value - minutes * 60)
    } else {
        String.format(Locale.US, "%.1f", value)
    }
}

private fun formatAgeLabel(months: Int): String {
    val years = months / 12
    val rest = months % 12
    return if (rest == 0) "${years}岁" else "${years}岁${rest}月"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwimRecordDetailCard(
    swimmers: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    records: List<SwimCompareRecord>
) {
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("分年龄成绩明细", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                swimmers.forEach { name ->
                    FilterChip(
                        selected = name == selected,
                        onClick = { onSelect(name) },
                        label = { Text(name) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (records.isEmpty()) {
                Text(
                    "$selected 暂无成绩，点右下角「录成绩」补充。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF6B7280)
                )
            } else {
                val byEvent = records.groupBy { it.event }
                byEvent.forEach { (event, list) ->
                    val expanded = expandedMap[event] ?: true
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(Color(0xFFF8FAFC), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedMap[event] = !expanded }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "$event（${list.size}条）",
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                tint = Color(0xFF6B7280)
                            )
                        }
                        if (expanded) {
                            list.forEach { record ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            record.ageLabel.ifEmpty { "年龄未知" },
                                            modifier = Modifier.width(86.dp),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            record.result,
                                            fontWeight = FontWeight.Bold,
                                            color = if (record.category == "比赛") {
                                                Color(0xFF1A2332)
                                            } else {
                                                Color(0xFF6B7280)
                                            }
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            record.category,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color(0xFF6B7280)
                                        )
                                    }
                                    Text(
                                        listOf(
                                            record.raceDate,
                                            record.competition,
                                            record.rank
                                        ).filter { it.isNotEmpty() }.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF6B7280)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSwimRecordDialog(
    saving: Boolean,
    defaultSwimmer: String,
    onDismiss: () -> Unit,
    onSave: (SwimRecordCreateRequest) -> Unit
) {
    var swimmer by remember { mutableStateOf(defaultSwimmer) }
    var event by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("比赛") }
    var raceDate by remember {
        mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
    }
    var result by remember { mutableStateOf("") }
    var competition by remember { mutableStateOf("") }
    var rank by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("录入游泳成绩") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("于子迪", "杨涴婷").forEach { name ->
                        FilterChip(
                            selected = swimmer == name,
                            onClick = { swimmer = name },
                            label = { Text(name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = event,
                    onValueChange = { event = it },
                    label = { Text("项目") },
                    placeholder = { Text("如 50自 / 100自 / 200混") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("比赛", "训练").forEach { value ->
                        FilterChip(
                            selected = category == value,
                            onClick = { category = value },
                            label = { Text(value) }
                        )
                    }
                }
                OutlinedTextField(
                    value = raceDate,
                    onValueChange = { raceDate = it },
                    label = { Text("日期（用于计算比赛时年龄）") },
                    placeholder = { Text("yyyy-MM-dd") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = result,
                    onValueChange = { result = it },
                    label = { Text("成绩") },
                    placeholder = { Text("如 00:29.50 或 29.50") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = competition,
                    onValueChange = { competition = it },
                    label = { Text("赛事名称（训练可留空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rank,
                    onValueChange = { rank = it },
                    label = { Text("名次（可留空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        SwimRecordCreateRequest(
                            swimmerName = swimmer,
                            event = event.trim(),
                            result = result.trim(),
                            category = category,
                            competitionName = competition.trim(),
                            raceDate = raceDate.trim(),
                            rank = rank.trim()
                        )
                    )
                },
                enabled = !saving && event.isNotBlank() && result.isNotBlank()
            ) {
                Text(if (saving) "保存中…" else "保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("取消") }
        }
    )
}