package com.ivor.openstream.presentation.player.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ivor.openstream.domain.model.SkipSegment
import com.ivor.openstream.domain.model.SkipType

class SmartSkipEditorModel(
    val durationMs: Long,
    val positionMs: Long,
    val segments: List<SkipSegment>,
    val learning: Boolean,
    val canLearn: Boolean,
    val canAnalyzeAudio: Boolean,
    val audioStatus: String,
    val onLearning: (Boolean) -> Unit,
    val onAnalyzeAudio: () -> Unit,
    val onSave: (SkipType, String, Long, Long) -> Unit
)

internal fun LazyListScope.smartSkipPage(model: SmartSkipEditorModel?) {
    if (model == null) return
    item(key = "recognition-status") {
        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Vista Recognition Engine", style = MaterialTheme.typography.titleMedium)
            Text(if (model.canLearn) "Reconhecimento experimental de aberturas. As sugestões nunca saltam automaticamente."
                 else "Modo leve: apenas marcações. Sem análise de áudio ou imagem na TV.",
                style = MaterialTheme.typography.bodySmall)
            if (model.canLearn) TextButton(onClick = { model.onLearning(!model.learning) }) {
                Text(if (model.learning) "Desativar reconhecimento visual" else "Ativar reconhecimento visual")
            }
            if (model.canAnalyzeAudio) {
                TextButton(onClick = model.onAnalyzeAudio) { Text("Analisar áudio do ficheiro local") }
                Text(model.audioStatus.ifBlank { "A análise pausa a reprodução e tem um limite de 25 segundos." },
                    style = MaterialTheme.typography.bodySmall)
            }
            Text("Ajusta os tempos em segundos. Usa a posição atual ou digita o valor. As correções são guardadas para esta versão do episódio.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
    SkipType.entries.forEach { type ->
        item(key = "marker-${type.name}") {
            val segment = model.segments.firstOrNull { it.type == type }
            var start by remember(type, segment?.startMs) { mutableStateOf(segment?.startMs?.div(1000)?.toString().orEmpty()) }
            var end by remember(type, segment?.endMs) { mutableStateOf(segment?.endMs?.div(1000)?.toString().orEmpty()) }
            val a = start.toLongOrNull()?.takeIf { it in 0..43_200 }?.times(1000)
            val z = end.toLongOrNull()?.takeIf { it in 0..43_200 }?.times(1000)
            Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(type.labelRes), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value=start, onValueChange={ start=it.filter(Char::isDigit).take(5) },
                        label={ Text("Início (s)") }, singleLine=true, keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),
                        modifier=Modifier.weight(1f))
                    OutlinedTextField(value=end, onValueChange={ end=it.filter(Char::isDigit).take(5) },
                        label={ Text("Fim (s)") }, singleLine=true, keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),
                        modifier=Modifier.weight(1f))
                }
                TextButton(onClick={ start=(model.positionMs/1000).toString() }) { Text("Usar posição atual como início") }
                TextButton(onClick={ end=(model.positionMs/1000).toString() }) { Text("Usar posição atual como fim") }
                Button(enabled=a!=null && z!=null && z>a && z<=model.durationMs, onClick={
                    if(a!=null && z!=null) model.onSave(type,"manual",a,z)
                }) { Text("Guardar marcação") }
                TextButton(onClick={ model.onSave(type,"hide",0,0) }) { Text("Ocultar este botão") }
                TextButton(onClick={ model.onSave(type,"auto",0,0) }) { Text("Restaurar marcação automática") }
            }
        }
    }
}
