package br.com.readingmax.data.artwork

import br.com.readingmax.data.CoverOrigin
import br.com.readingmax.data.FaceCrop
import kotlinx.serialization.Serializable

enum class ImageType { FRONT, SPINE, WRAP, PERSPECTIVE, PADDED_FRONT }

@Serializable
data class EditionImage(
    val isbn: String,
    val type: ImageType,
    val origin: CoverOrigin,
    val url: String,
    val link: String,
    val review: Boolean = false,
    val social: Boolean = false,
    val crop: FaceCrop? = null,
) {
    val offline get() = origin != CoverOrigin.GOOGLE
    val exportable get() = when (origin) {
        CoverOrigin.GOOGLE -> false
        CoverOrigin.BAU, CoverOrigin.BRASIL -> social
        else -> true
    }
}

internal data class ImageSet(val images: List<EditionImage> = emptyList(), val spineRatio: Float? = null)
