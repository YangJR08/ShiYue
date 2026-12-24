package com.example.shiyue.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val light = lightColorScheme(
    primary=Color(0xFF1764E6), onPrimary=Color.White, primaryContainer=Color(0xFFE0ECFF),
    onPrimaryContainer=Color(0xFF11449C), surface=Color(0xFFF4F5F8), background=Color(0xFFF4F5F8),
    surfaceContainer=Color.White, surfaceVariant=Color(0xFFE8EBF1),
    onSurface=Color(0xFF15171C), onSurfaceVariant=Color(0xFF626873), error=Color(0xFFC52F40)
)
private val dark = darkColorScheme(
    primary=Color(0xFF90BBFF), onPrimary=Color(0xFF082752), primaryContainer=Color(0xFF183767),
    onPrimaryContainer=Color(0xFFDCEAFF), surface=Color(0xFF101114), background=Color(0xFF101114),
    surfaceContainer=Color(0xFF212329), surfaceVariant=Color(0xFF2E3139),
    onSurface=Color(0xFFF5F6F9), onSurfaceVariant=Color(0xFFB1B6C1), error=Color(0xFFFF8995)
)

@Composable fun ShiYueTheme(darkTheme:Boolean=isSystemInDarkTheme(),content:@Composable ()->Unit) {
    MaterialTheme(colorScheme=if(darkTheme) dark else light, typography=Typography, content=content)
}
