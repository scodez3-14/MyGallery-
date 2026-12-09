package com.fastgallery.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.fastgallery.app.image.GalleryImageLoader

class FastGalleryApp : Application(), ImageLoaderFactory {

    val galleryImageLoader: ImageLoader by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        GalleryImageLoader.create(this)
    }

    override fun newImageLoader(): ImageLoader = galleryImageLoader
}
