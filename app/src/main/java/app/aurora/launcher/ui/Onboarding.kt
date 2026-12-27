package app.aurora.launcher.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.aurora.launcher.MainActivity
import app.aurora.launcher.MainViewModel
import app.aurora.launcher.data.ThemeMode

@Composable
fun Onboarding(vm: MainViewModel) {
    val settings = LocalSettings.current
    val motion = LocalMotion.current
    val activity = LocalActivity.current as MainActivity
    var step by rememberSaveable { mutableIntStateOf(0) }

    Surface(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                slideInHorizontally(motion.spec()) { it } togetherWith slideOutHorizontally(motion.spec()) { -it }
            },
            label = "onboarding",
        ) { current ->
            Column(
                Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp, androidx.compose.ui.Alignment.CenterVertically),
            ) {
                if (current == 0) {
                    Text("Выберите тему", style = MaterialTheme.typography.displaySmall)
                    Text("Цвета берутся из ваших обоев.")
                    Choice("Тема", ThemeMode.entries, settings.theme, { it.title }) { v -> vm.update { it.copy(theme = v) } }
                    Button(onClick = { step = 1 }, modifier = Modifier.fillMaxWidth()) { Text("Дальше") }
                } else {
                    Text("Сделайте Aurora главным экраном", style = MaterialTheme.typography.displaySmall)
                    Text("Вернуть прежний лаунчер можно в настройках Android в любой момент.")
                    Button(onClick = { activity.requestDefaultLauncher() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Назначить по умолчанию")
                    }
                    TextButton(onClick = { vm.update { it.copy(onboarded = true) } }, modifier = Modifier.fillMaxWidth()) {
                        Text("Начать")
                    }
                }
            }
        }
    }
}
