package io.github.artcraftandroid.pdfcraft.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.artcraftandroid.pdfcraft.R
import io.github.artcraftandroid.pdfcraft.ui.LucideIcons

private data class LicenceTextSection(val title: String, val body: String)

private data class LicenceCardModel(
    val title: String,
    val badge: String,
    val source: String? = null,
    val copyright: String? = null,
    val sections: List<LicenceTextSection>,
)

/** Decode asset/licence text; some upstream notices ship as UTF-16LE (BOM). */
private fun readLicenceAsset(context: android.content.Context, name: String): String =
    runCatching {
        val bytes = context.assets.open("licences/$name").use { it.readBytes() }
        decodeLicenceBytes(bytes)
    }.getOrDefault("")

private fun decodeLicenceBytes(bytes: ByteArray): String {
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
        return String(bytes, Charsets.UTF_16LE).removePrefix("\uFEFF")
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
        return String(bytes, Charsets.UTF_16BE).removePrefix("\uFEFF")
    }
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    return String(bytes, Charsets.UTF_8)
}

private fun licenceDocs(context: android.content.Context): Map<String, String> =
    listOf(
        "LICENSE-MIT.txt",
        "LICENSE-APACHE.txt",
        "NOTICE.txt",
        "MPL-2.0.txt",
        "LICENSE-lucide.txt",
        "OFL-Inter.txt",
        "OFL-DancingScript.txt",
        "LICENSE-foxit.txt",
        "LICENSE-adobe-cmaps.txt",
        "CC-BY-SA-4.0.txt",
        "ICU4X-LICENSE.txt",
        "hayro-LICENSE-MIT.txt",
        "hayro-LICENSE-APACHE.txt",
        "CGATS_LICENSE.txt",
    ).associate { name -> name to readLicenceAsset(context, name) }

private fun splitBadgeCopyright(terms: String): Pair<String, String?> {
    val main = terms.substringBefore(';').trim()
    val comma = main.indexOf(',')
    if (comma < 0) return main to null
    val badge = main.substring(0, comma).trim()
    val rest = main.substring(comma + 1).trim().removePrefix("by ").removePrefix("By ")
    return badge to rest.ifEmpty { null }
}

private fun shortenBadge(badge: String): String = when {
    badge.startsWith("SIL Open Font License", ignoreCase = true) -> "OFL-1.1"
    badge.contains("Apache-2.0", ignoreCase = true) && badge.contains("MIT", ignoreCase = true) &&
        badge.contains("compatible", ignoreCase = true) -> "MIT · Apache-2.0"
    else -> badge
}

@Composable
private fun rememberLicenceCards(docs: Map<String, String>): List<LicenceCardModel> {
  fun docSection(title: String, asset: String) =
        docs[asset]?.takeIf { it.isNotBlank() }?.let { LicenceTextSection(title, it) }

    val (pdfBadge, pdfCopyright) = splitBadgeCopyright(stringResource(R.string.root_licence_pdfcraft_terms))
    val (uniBadge, uniCopyright) = splitBadgeCopyright(stringResource(R.string.root_licence_uniffi_terms))
    val (lucideBadge, lucideCopyright) = splitBadgeCopyright("ISC, Lucide Contributors")
    val (interBadge, interCopyright) = splitBadgeCopyright("SIL Open Font License 1.1, The Inter Project Authors")
    val (danceBadge, danceCopyright) = splitBadgeCopyright("SIL Open Font License 1.1, The Dancing Script Project Authors")
    val (foxitBadge, foxitCopyright) = splitBadgeCopyright("BSD-3-Clause, Foxit Software Inc. and the PDFium Authors")
    val (cmapsBadge, cmapsCopyright) = splitBadgeCopyright("BSD-3-Clause, Adobe")
    val (ocrsBadge, ocrsCopyright) = splitBadgeCopyright(stringResource(R.string.root_licence_ocrs_terms))
    val rustBadge = stringResource(R.string.root_licence_rust_badge)
    val (icuBadge, _) = splitBadgeCopyright(stringResource(R.string.root_licence_icu_terms))

    val ocrsExtra = stringResource(R.string.root_licence_ocrs_terms)
        .substringAfter(';', "")
        .trim()
        .takeIf { it.isNotEmpty() }

    val rustSections = listOfNotNull(
        docSection(stringResource(R.string.root_licence_doc_notice), "NOTICE.txt"),
        docSection(stringResource(R.string.root_licence_hayro_mit), "hayro-LICENSE-MIT.txt"),
        docSection(stringResource(R.string.root_licence_hayro_apache), "hayro-LICENSE-APACHE.txt"),
        docSection(stringResource(R.string.root_licence_cgats), "CGATS_LICENSE.txt"),
    )

    val pdfSections = listOfNotNull(
        docSection(stringResource(R.string.root_licence_doc_mit), "LICENSE-MIT.txt"),
        docSection(stringResource(R.string.root_licence_doc_apache), "LICENSE-APACHE.txt"),
        docSection(stringResource(R.string.root_licence_doc_notice), "NOTICE.txt"),
    )

    val uniSections = listOfNotNull(
        docSection(stringResource(R.string.root_licence_doc_mpl), "MPL-2.0.txt"),
        stringResource(R.string.root_licence_uniffi_source_offer).takeIf { it.isNotBlank() }
            ?.let { LicenceTextSection(stringResource(R.string.root_licence_uniffi_source_heading), it) },
    )

    return listOf(
        LicenceCardModel(
            title = stringResource(R.string.root_licence_pdfcraft),
            badge = shortenBadge(pdfBadge),
            copyright = pdfCopyright,
            sections = pdfSections,
        ),
        LicenceCardModel(
            title = stringResource(R.string.root_licence_uniffi),
            badge = shortenBadge(uniBadge),
            source = stringResource(R.string.root_licence_uniffi_source),
            copyright = uniCopyright,
            sections = uniSections,
        ),
        LicenceCardModel(
            title = stringResource(R.string.root_licence_jna),
            badge = "Apache-2.0",
            sections = emptyList(),
        ),
        LicenceCardModel(
            title = stringResource(R.string.root_licence_android_stack),
            badge = "Apache-2.0",
            sections = emptyList(),
        ),
        LicenceCardModel(
            title = stringResource(R.string.root_licence_lucide),
            badge = shortenBadge(lucideBadge),
            copyright = lucideCopyright,
            sections = listOfNotNull(docSection(stringResource(R.string.root_licence_lucide), "LICENSE-lucide.txt")),
        ),
        LicenceCardModel(
            title = stringResource(R.string.root_licence_inter),
            badge = shortenBadge(interBadge),
            copyright = interCopyright,
            sections = listOfNotNull(docSection(stringResource(R.string.root_licence_inter), "OFL-Inter.txt")),
        ),
        LicenceCardModel(
            title = stringResource(R.string.root_licence_dancing_script),
            badge = shortenBadge(danceBadge),
            copyright = danceCopyright,
            sections = listOfNotNull(docSection(stringResource(R.string.root_licence_dancing_script), "OFL-DancingScript.txt")),
        ),
        LicenceCardModel(
            title = stringResource(R.string.root_licence_foxit),
            badge = shortenBadge(foxitBadge),
            copyright = foxitCopyright,
            sections = listOfNotNull(docSection(stringResource(R.string.root_licence_foxit), "LICENSE-foxit.txt")),
        ),
        LicenceCardModel(
            title = stringResource(R.string.root_licence_cmaps),
            badge = shortenBadge(cmapsBadge),
            copyright = cmapsCopyright,
            sections = listOfNotNull(docSection(stringResource(R.string.root_licence_cmaps), "LICENSE-adobe-cmaps.txt")),
        ),
        LicenceCardModel(
            title = stringResource(R.string.root_licence_ocrs),
            badge = shortenBadge(ocrsBadge),
            source = ocrsExtra,
            copyright = ocrsCopyright,
            sections = listOfNotNull(docSection(stringResource(R.string.root_licence_ocrs), "CC-BY-SA-4.0.txt")),
        ),
        LicenceCardModel(
            title = stringResource(R.string.root_licence_rust),
            badge = shortenBadge(rustBadge),
            sections = rustSections,
        ),
        LicenceCardModel(
            title = stringResource(R.string.root_licence_icu),
            badge = shortenBadge(icuBadge),
            sections = listOfNotNull(docSection(stringResource(R.string.root_licence_icu), "ICU4X-LICENSE.txt")),
        ),
    )
}

/** The open-source licences of what the app is built from. */
@Composable
fun LicencesScreen(vm: AppViewModel) {
    val c = pdfColors
    val context = LocalContext.current
    val docs = remember { licenceDocs(context) }
    val cards = rememberLicenceCards(docs)
    var detailIndex by remember { mutableIntStateOf(-1) }

    fun close() {
        if (detailIndex >= 0) detailIndex = -1 else vm.showLicences = false
    }

    BackHandler(onBack = ::close)

    if (detailIndex in cards.indices) {
        LicenceDetailScreen(cards[detailIndex], onBack = { detailIndex = -1 })
        return
    }

    Column(Modifier.fillMaxSize().background(c.surface).safeTopPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) {
                BarIcon(LucideIcons.ArrowLeft, stringResource(R.string.common_back), ::close)
            }
            Text(
                stringResource(R.string.home_licences),
                color = c.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text(
                stringResource(R.string.root_licence_intro),
                color = c.textSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(bottom = 16.dp),
            )
            cards.forEachIndexed { index, card ->
                LicenceCard(card) { detailIndex = index }
                Spacer(Modifier.height(12.dp))
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun LicenceCard(model: LicenceCardModel, onClick: () -> Unit) {
    val c = pdfColors
    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
        color = c.surfaceRaised,
        shape = shape,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Text(
                    model.title,
                    color = c.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                LicenceBadge(model.badge)
            }
            model.source?.let { source ->
                Text(
                    source,
                    color = c.accent,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 8.dp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            model.copyright?.let { copy ->
                Text(
                    copy,
                    color = c.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = if (model.source != null) 6.dp else 8.dp),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LicenceBadge(text: String) {
    val c = pdfColors
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier
            .clip(shape)
            .background(c.accent.copy(alpha = 0.22f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text, color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LicenceDetailScreen(model: LicenceCardModel, onBack: () -> Unit) {
    val c = pdfColors
    Column(Modifier.fillMaxSize().background(c.surface).safeTopPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) {
                BarIcon(LucideIcons.ArrowLeft, stringResource(R.string.common_back), onBack)
            }
            Text(
                model.title,
                color = c.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 16.dp),
            )
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                LicenceBadge(model.badge)
            }
            model.source?.let {
                Text(it, color = c.accent, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            }
            model.copyright?.let {
                Text(it, color = c.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
            if (model.sections.isEmpty()) {
                Text(
                    model.badge,
                    color = c.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 20.dp),
                )
            } else {
                model.sections.forEach { section ->
                    Text(
                        section.title,
                        color = c.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 20.dp),
                    )
                    Text(
                        section.body,
                        color = c.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}