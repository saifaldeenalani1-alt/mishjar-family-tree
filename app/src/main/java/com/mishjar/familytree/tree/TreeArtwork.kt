package com.mishjar.familytree.tree

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.mishjar.familytree.R
import com.mishjar.familytree.data.Gender
import com.mishjar.familytree.data.TreeStyle

/**
 * Loads and caches the museum-grade painterly poster backgrounds and transparent
 * watercolor botanical leaf sprites from `res/drawable-nodpi/`.
 */
class TreeArtwork private constructor(
    val meadowPoster: Bitmap,
    val parchmentPoster: Bitmap,
    val oakTrunkRoots: Bitmap,
    val oakBarkTexture: Bitmap,
    val leafEmerald: Bitmap,
    val leafOlive: Bitmap,
    val leafGold: Bitmap,
    val leafCream: Bitmap,
    val leafRose: Bitmap,
    val leafRoseDeep: Bitmap,
    val leafBlushCream: Bitmap,
) {
    fun posterFor(style: TreeStyle): Bitmap =
        if (style == TreeStyle.MEADOW_SKY) meadowPoster else parchmentPoster

    fun leafFor(role: LeafRole, gender: Gender = Gender.MALE): Bitmap = when {
        role == LeafRole.COMPANION_SPOUSE && gender == Gender.FEMALE -> leafBlushCream
        role == LeafRole.COMPANION_SPOUSE -> leafCream
        gender == Gender.FEMALE && (role == LeafRole.ORIGIN_MAJOR || role == LeafRole.ORIGIN_BRANCH) -> leafRoseDeep
        gender == Gender.FEMALE -> leafRose
        role == LeafRole.ORIGIN_MAJOR -> leafGold
        role == LeafRole.ORIGIN_BRANCH -> leafOlive
        role == LeafRole.TERMINAL_LEAF -> leafEmerald
        else -> leafCream
    }

    fun accentLeaf(isOlive: Boolean): Bitmap =
        if (isOlive) leafOlive else leafEmerald

    companion object {
        @Volatile
        private var instance: TreeArtwork? = null

        fun get(context: Context): TreeArtwork = instance ?: synchronized(this) {
            instance ?: run {
                val res = context.applicationContext.resources
                val opts = BitmapFactory.Options().apply {
                    inScaled = false
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                TreeArtwork(
                    meadowPoster = BitmapFactory.decodeResource(res, R.drawable.poster_meadow_base, opts),
                    parchmentPoster = BitmapFactory.decodeResource(res, R.drawable.poster_parchment_base, opts),
                    oakTrunkRoots = BitmapFactory.decodeResource(res, R.drawable.oak_trunk_roots, opts),
                    oakBarkTexture = BitmapFactory.decodeResource(res, R.drawable.oak_bark_texture, opts),
                    leafEmerald = BitmapFactory.decodeResource(res, R.drawable.leaf_emerald, opts),
                    leafOlive = BitmapFactory.decodeResource(res, R.drawable.leaf_olive, opts),
                    leafGold = BitmapFactory.decodeResource(res, R.drawable.leaf_gold, opts),
                    leafCream = BitmapFactory.decodeResource(res, R.drawable.leaf_cream, opts),
                    leafRose = BitmapFactory.decodeResource(res, R.drawable.leaf_rose, opts),
                    leafRoseDeep = BitmapFactory.decodeResource(res, R.drawable.leaf_rose_deep, opts),
                    leafBlushCream = BitmapFactory.decodeResource(res, R.drawable.leaf_blush_cream, opts),
                )
            }.also { instance = it }
        }
    }
}
