package com.musicmp3.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.musicmp3.app.ui.ImportUiState

@Composable
fun AddLinkScreen(
    state: ImportUiState,
    onUrlChange: (String) -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .padding(24.dp),
        verticalArrangement = Arrangement.Top
    ) {
        Text(
            text = "Ajouter un lien",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Collez un lien YouTube (youtube.com, youtu.be, music.youtube.com) " +
                "ou un fichier audio direct (.mp3, .m4a, .ogg, .flac, .wav). " +
                "Vous pouvez aussi partager un lien vers cette app.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))

        OutlinedTextField(
            value = state.urlInput,
            onValueChange = onUrlChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Lien YouTube ou audio") },
            placeholder = { Text("https://youtu.be/… ou fichier.mp3") },
            minLines = 3,
            shape = RoundedCornerShape(16.dp),
            enabled = !state.isDownloading
        )

        Spacer(Modifier.height(16.dp))

        Button(
            onClick = onDownload,
            enabled = !state.isDownloading && state.urlInput.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (state.isDownloading) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.height(22.dp)
                )
            } else {
                Text("Télécharger dans la playlist")
            }
        }

        state.message?.let { message ->
            Spacer(Modifier.height(16.dp))
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.isError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.align(Alignment.Start)
            )
        }

        Spacer(Modifier.height(28.dp))
        Text(
            text = "Astuce",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Depuis Chrome, WhatsApp ou YouTube : Partager → Music MP3. " +
                "Pour YouTube, le titre, la chaîne et la miniature sont récupérés automatiquement.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
