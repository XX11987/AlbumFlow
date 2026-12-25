package com.albumflow.ui.roots

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.albumflow.AppGraph
import com.albumflow.R
import com.albumflow.ui.components.illustration
import com.albumflow.ui.theme.AppSpacing
import com.albumflow.ui.theme.AppTextStyles
import kotlinx.coroutines.launch

/**
 * 首屏门禁：纸本扉页风格，左对齐排版 + 水墨插图 + 目录结构示意。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RootScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: SecurityException) {
            // 个别系统实现不返回持久化授权，此时只在本次进程内可读
        }
        scope.launch { AppGraph.repository.addRoot(uri) }
    }

    val structureSteps = listOf(
        stringResource(R.string.root_structure_root),
        stringResource(R.string.root_structure_album),
        stringResource(R.string.root_structure_chapter),
        stringResource(R.string.root_structure_image)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = AppSpacing.xxl)
    ) {
        Spacer(Modifier.weight(0.6f))

        Image(
            painter = illustration(
                R.drawable.illus_onboarding_light,
                R.drawable.illus_onboarding_dark
            ),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.sm)
                .aspectRatio(4f / 3f)
        )

        Spacer(Modifier.height(AppSpacing.xxl))

        Text(
            text = stringResource(R.string.root_title),
            style = AppTextStyles.onboardingTitle,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(Modifier.height(AppSpacing.sm))

        Text(
            text = stringResource(R.string.root_slogan),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(AppSpacing.xl))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            structureSteps.forEachIndexed { index, label ->
                if (index > 0) {
                    Text(
                        text = "›",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(AppSpacing.md))

        Text(
            text = stringResource(R.string.root_privacy_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.weight(1f))

        Button(
            onClick = { picker.launch(null) },
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text(
                text = stringResource(R.string.root_pick),
                style = MaterialTheme.typography.labelLarge
            )
        }

        Spacer(Modifier.height(AppSpacing.xxxl))
    }
}
