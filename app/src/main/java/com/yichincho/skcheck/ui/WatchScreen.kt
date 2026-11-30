@file:OptIn(ExperimentalMaterial3Api::class)

package com.yichincho.skcheck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yichincho.skcheck.data.Market
import com.yichincho.skcheck.data.Rules
import com.yichincho.skcheck.data.Stock
import com.yichincho.skcheck.data.ShotHit
import com.yichincho.skcheck.data.Store
import com.yichincho.skcheck.data.Watch
import com.yichincho.skcheck.data.WatchSort
import com.yichincho.skcheck.data.changePct
import com.yichincho.skcheck.data.fmtDayMs
import com.yichincho.skcheck.data.fmtPct
import com.yichincho.skcheck.data.fmtPrice
import com.yichincho.skcheck.data.fmtTime
import com.yichincho.skcheck.data.latestScore
import com.yichincho.skcheck.data.shotHistory
import com.yichincho.skcheck.data.todayTaipei

fun Stock.firedToday(today: String) = rules.any { it.lastFiredDay == today }

private const val SCOPE_RECENT = "recent"
private const val SCOPE_ALL = "all"

@Composable
fun WatchScreen(onOpen: (String) -> Unit, onAdd: () -> Unit) {
    val stocks by Store.stocks.collectAsStateWithLifecycle()
    val trades by Store.trades.collectAsStateWithLifecycle()
    val shots by Store.snapshots.collectAsStateWithLifecycle()
    val refreshing by Store.refreshing.collectAsStateWithLifecycle()
    val status by Store.status.collectAsStateWithLifecycle()
    val settings by Store.settings.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    /** 選股表週別下拉：RECENT = 最近 2 週、ALL = 全部，其他是某一週的日期。 */
    var scope by rememberSaveable { mutableStateOf(SCOPE_RECENT) }
    var menuOpen by remember { mutableStateOf(false) }

    val today = todayTaipei()
    val weeks = Watch.sheetWeeks(shots)
    val scopeCodes: Set<String>? = when (scope) {
        SCOPE_ALL -> null
        SCOPE_RECENT -> if (weeks.isEmpty()) null else weeks.flatMap { it.second }.toSet()
        else -> weeks.firstOrNull { it.first == scope }?.second ?: weeks.flatMap { it.second }.toSet().ifEmpty { null }
    }
    val scoped = if (scopeCodes == null) stocks else stocks.filter { it.code in scopeCodes }
    val fired = scoped.filter { it.firedToday(today) }
    val held = scoped.filter { s -> trades.filter { it.symbol == s.symbol }.sumOf { if (it.side.name == "BUY") it.qty else -it.qty } > 0 }
    val picked = when (filter) {
        1 -> fired
        2 -> held
        else -> scoped
    }
    val shown = Watch.sort(Watch.filter(picked, query), settings.watchSort, settings.watchSortDesc)
    val newest = stocks.maxOfOrNull { it.quoteTime } ?: 0

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    (if (Market.isOpen()) "盤中 · 每 ${settings.intervalMin} 分檢查" else "已收盤") + " · 報價 ${fmtTime(newest)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("觀察清單", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            if (refreshing) {
                CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
            } else {
                IconButton(onClick = { Store.refreshInBackground() }) { Icon(Icons.Rounded.Refresh, contentDescription = "立即更新報價") }
            }
        }
        if (status.isNotEmpty()) {
            Text(status, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp))
        }
        if (fired.isNotEmpty()) {
            val m = LocalMarketColors.current
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth()
                    .background(m.alertBg, RoundedCornerShape(12.dp)).clickable { filter = 1 }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = m.alertFg)
                Spacer(Modifier.size(10.dp))
                Text("今天 ${fired.size} 檔已觸發，點一下查看再決定要不要買", fontSize = 14.sp)
            }
        }
        if (weeks.isNotEmpty()) {
            fun label(key: String): String = when (key) {
                SCOPE_ALL -> "全部股票 · ${stocks.size} 檔"
                SCOPE_RECENT -> "最近 ${weeks.size} 週選股 · ${stocks.count { s -> weeks.any { s.code in it.second } }} 檔"
                else -> {
                    val i = weeks.indexOfFirst { it.first == key }
                    val codes = weeks.getOrNull(i)?.second.orEmpty()
                    (if (i == 0) "最新 " else "前一週 ") + "$key 選股 · ${stocks.count { it.code in codes }} 檔"
                }
            }
            val current = if (scope == SCOPE_ALL || weeks.any { it.first == scope }) scope else SCOPE_RECENT
            ExposedDropdownMenuBox(
                expanded = menuOpen, onExpandedChange = { menuOpen = it },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            ) {
                OutlinedTextField(
                    value = label(current), onValueChange = {}, readOnly = true, singleLine = true,
                    label = { Text("選股週別") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuOpen) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    (listOf(SCOPE_RECENT) + weeks.map { it.first } + SCOPE_ALL).forEach { key ->
                        DropdownMenuItem(text = { Text(label(key)) }, onClick = { scope = key; menuOpen = false })
                    }
                }
            }
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = filter == 0, onClick = { filter = 0 }, label = { Text("全部 ${scoped.size}") })
            FilterChip(selected = filter == 1, onClick = { filter = 1 }, label = { Text("已觸發 ${fired.size}") })
            FilterChip(selected = filter == 2, onClick = { filter = 2 }, label = { Text("已持有 ${held.size}") })
        }
        if (stocks.isNotEmpty()) {
            OutlinedTextField(
                query, { query = it },
                placeholder = { Text("搜尋代號或名稱") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "清除搜尋") }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("排序", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                WatchSort.entries.forEach { by ->
                    val on = settings.watchSort == by
                    val arrow = if (!on) "" else if (settings.watchSortDesc) " ↓" else " ↑"
                    FilterChip(
                        selected = on,
                        onClick = {
                            Store.updateSettings {
                                if (it.watchSort == by) it.copy(watchSortDesc = !it.watchSortDesc)
                                else it.copy(watchSort = by, watchSortDesc = Watch.defaultDesc(by))
                            }
                        },
                        label = { Text(by.label + arrow) },
                    )
                }
            }
            if (query.isNotBlank()) {
                Text("找到 ${shown.size} 檔", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp))
            }
        }

        if (stocks.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("還沒有觀察的股票", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text("到「新增」輸入代號、匯入 CSV 或貼上截圖。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.Button(onClick = onAdd) { Text("新增股票") }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(shown, key = { it.symbol }) { s -> StockRow(s, shotHistory(shots, s.code), today, onClick = { onOpen(s.symbol) }) }
        }
    }
}

@Composable
private fun StockRow(s: Stock, hits: List<ShotHit>, today: String, onClick: () -> Unit) {
    val shot = hits.firstOrNull()?.row
    val diff = if (s.prevClose > 0) changePct(s.price, s.prevClose) else 0.0
    val m = LocalMarketColors.current
    Column(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.size(8.dp))
            Text(s.code, fontFamily = Mono, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (Watch.isLimitUp(s)) {
                Spacer(Modifier.size(8.dp))
                Pill("漲停", m.up, MaterialTheme.colorScheme.surfaceContainer)
            }
            val score = hits.latestScore()
            if (score.isNotBlank()) {
                Spacer(Modifier.size(8.dp))
                ScorePill(score)
            }
            Spacer(Modifier.weight(1f))
            Text(if (s.price > 0) fmtPrice(s.price) else "—", fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val enabled = s.rules.filter { it.enabled }
            Text(
                if (enabled.isEmpty()) "沒有開啟的提醒" else enabled.joinToString("、") { Rules.title(it) },
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (s.base > 0 && s.price > 0) {
                val vsBase = changePct(s.price, s.base)
                Text("基準 ${fmtPct(vsBase)}", fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = changeColor(vsBase))
                Spacer(Modifier.size(10.dp))
            }
            Text("今日 ${fmtPct(diff)}", fontFamily = Mono, fontSize = 12.sp, color = changeColor(diff))
        }
        val baseText = when {
            s.baseIsPrevClose -> "基準 昨收"
            s.base > 0 -> "基準 ${fmtPrice(s.base)}" + if (s.baseNote.isNotBlank()) "（${s.baseNote}）" else ""
            else -> "基準 —"
        }
        Text(
            "新增 ${fmtDayMs(s.addedAt)} · $baseText" + if (hits.size > 1) " · 截圖 ${hits.size} 次" else "",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (shot != null && shot.reason.isNotBlank()) {
            Text("理由：${shot.reason}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (s.dayHigh > 0 && s.dayLow > 0) {
            Text("今日 高 ${fmtPrice(s.dayHigh)} · 低 ${fmtPrice(s.dayLow)}", fontFamily = Mono, fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (s.firedToday(today)) {
            val r = s.rules.first { it.lastFiredDay == today }
            Pill("已觸發 · ${Rules.title(r)} · 今天通知 ${r.firesToday(today)} 次", m.alertFg, MaterialTheme.colorScheme.surfaceContainer)
        }
        if (s.quoteError.isNotEmpty()) {
            Text(s.quoteError, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
        }
    }
}
