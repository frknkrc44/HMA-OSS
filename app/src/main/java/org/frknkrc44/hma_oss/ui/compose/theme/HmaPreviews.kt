package org.frknkrc44.hma_oss.ui.compose.theme

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/** Light and dark previews for design-system components. */
@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL)
annotation class HmaPreviews
