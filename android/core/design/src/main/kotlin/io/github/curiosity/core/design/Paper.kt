package io.github.curiosity.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Paper {
    val page = Color(0xFFFBF8F1)
    val ink = Color(0xFF202522)
    val muted = Color(0xFF686458)
    val rule = Color(0xFFDDD7C8)
    val wash = Color(0xFFF1EDE2)
    val highlight = Color(0xFFF6EAE1)
    val red = Color(0xFFB33416)
    val teal = Color(0xFF00675E)
}

@Composable
fun PaperTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Paper.teal,
            onPrimary = Color.White,
            background = Paper.page,
            onBackground = Paper.ink,
            surface = Paper.page,
            onSurface = Paper.ink,
            error = Paper.red,
        ),
        content = content,
    )
}

@Composable
fun Headline(title: String) {
    Text(
        buildAnnotatedString {
            append(title)
            if (title.endsWith("？")) addStyle(SpanStyle(color = Paper.red), title.lastIndex, title.length)
        },
        style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading),
        color = Paper.ink, fontSize = 27.sp, lineHeight = 36.sp,
        fontWeight = FontWeight.Bold, fontFamily = FontFamily.Serif,
    )
}

@Composable
fun MarginNote(text: String) {
    Row(
        Modifier.fillMaxWidth().background(Paper.highlight, RoundedCornerShape(6.dp)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text("✦", color = Paper.red)
        Text(text, fontSize = 15.sp, lineHeight = 23.sp, color = Paper.ink)
    }
}

@Composable
fun PageButton(label: String, arrow: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Paper.ink, contentColor = Paper.page),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Spacer(Modifier.padding(4.dp))
        Text(arrow, fontSize = 21.sp)
    }
}
