package org.financecontrol.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.financecontrol.app.ledger.AccountKind
import org.financecontrol.app.ledger.EntryKind
import org.financecontrol.app.ledger.Money
import java.math.BigInteger
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

val Forest = Color(0xFF132C27)
val Lime = Color(0xFFCBF477)
val Fog = Color(0xFFF2F5EF)

private val LightColors = lightColorScheme(
    primary = Color(0xFF23584B), onPrimary = Color.White, primaryContainer = Color(0xFFDCEDE4),
    onPrimaryContainer = Forest, background = Fog, onBackground = Color(0xFF172623),
    surface = Color(0xFFFCFDF9), onSurface = Color(0xFF172623), surfaceVariant = Color(0xFFE6ECE4),
    onSurfaceVariant = Color(0xFF495952), outline = Color(0xFF6D7E75), secondary = Color(0xFF41644A),
    tertiary = Color(0xFF385F73), error = Color(0xFFA22F39),
)
private val DarkColors = darkColorScheme(
    primary = Lime, onPrimary = Forest, primaryContainer = Color(0xFF284538),
    onPrimaryContainer = Color(0xFFD9F2D2), background = Color(0xFF111C19), onBackground = Color(0xFFE5EEE7),
    surface = Color(0xFF1A2722), onSurface = Color(0xFFE5EEE7), surfaceVariant = Color(0xFF27382F),
    onSurfaceVariant = Color(0xFFC0D0C6), outline = Color(0xFF81968A), secondary = Color(0xFFC2DAA4),
    tertiary = Color(0xFFACD0E3), error = Color(0xFFFFB2B7),
)

private val type = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 39.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 31.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 27.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
)

@Composable
fun FinanceTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = type, content = content)
}

@Composable
fun tr(en: String, ru: String): String = if (LocalConfiguration.current.locales[0].language == "ru") ru else en

@Composable
fun money(minor: BigInteger, currency: String): String = Money.format(minor, currency, LocalConfiguration.current.locales[0])

@Composable
fun displayDate(date: LocalDate): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalConfiguration.current.locales[0]).format(date)

@Composable
fun EntryKind.label(): String = when (this) {
    EntryKind.INCOME -> tr("Income", "Доход")
    EntryKind.EXPENSE -> tr("Expense", "Расход")
    EntryKind.TRANSFER -> tr("Transfer", "Перевод")
    EntryKind.REFUND -> tr("Refund", "Возврат")
    EntryKind.ADJUSTMENT -> tr("Adjustment", "Корректировка")
}

@Composable
fun AccountKind.label(): String = when (this) {
    AccountKind.CASH -> tr("Cash", "Наличные")
    AccountKind.DEBIT -> tr("Debit card", "Дебетовая карта")
    AccountKind.CREDIT -> tr("Credit card", "Кредитная карта")
    AccountKind.BANK -> tr("Bank account", "Банковский счёт")
    AccountKind.SAVINGS -> tr("Savings", "Накопительный счёт")
    AccountKind.VIRTUAL -> tr("Virtual account", "Виртуальный счёт")
    AccountKind.OTHER -> tr("Other", "Другой")
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
    }
}

@Composable
fun Heading(title: String, detail: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge)
        if (detail != null) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ValueLine(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1.25f, fill = false), style = MaterialTheme.typography.titleMedium, overflow = TextOverflow.Clip)
    }
}
