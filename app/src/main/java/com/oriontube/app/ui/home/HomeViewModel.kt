package com.oriontube.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.oriontube.app.data.VideoItem
import com.oriontube.app.data.canonicalVideoUrl
import com.oriontube.app.data.feed.ChannelSubscription
import com.oriontube.app.data.feed.FeedCache
import com.oriontube.app.data.feed.FeedDatabase
import com.oriontube.app.data.feed.FeedSource
import com.oriontube.app.data.rating.VideoRatingDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val feedDao = FeedDatabase.get(app).feed()
    private val ratingDao = VideoRatingDatabase.get(app).ratings()
    private val cache = FeedCache(app)
    val history = feedDao.observeHistory().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val subscriptions = feedDao.observeSubscriptions().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val ratings = ratingDao.observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val refreshCounter = MutableStateFlow(0)
    private val attemptedLegacy = mutableSetOf<String>()
    var videos by mutableStateOf<List<VideoItem>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    init {
        // Muestra la última mezcla al instante, incluso sin conexión.
        cache.load().takeIf { it.isNotEmpty() }?.let { videos = it }
        // Recupera el canal de likes guardados antes de que existiese historial de videos.
        viewModelScope.launch {
            combine(history, ratings, refreshCounter) { h, r, _ -> h to r }.collect { (h, r) ->
                val known = h.filter { it.channelUrl.isNotBlank() }.map { canonicalVideoUrl(it.videoUrl) }.toSet()
                r.asSequence().filter { it.rating == 1 }.map { canonicalVideoUrl(it.videoUrl) }
                    .filter { it !in known && it !in attemptedLegacy }.take(12).toList().forEach { url ->
                        attemptedLegacy.add(url)
                        try { feedDao.addLegacyLike(FeedSource.likedVideo(url)) }
                        catch (e: CancellationException) { throw e }
                        catch (_: Exception) { /* se podrá reintentar al actualizar */ }
                    }
            }
        }
        viewModelScope.launch {
            combine(history, subscriptions, ratings, refreshCounter) { h, subscriptions, ratings, refresh ->
                val liked = ratings.filter { it.rating == 1 }.map { canonicalVideoUrl(it.videoUrl) }.toSet()
                val weighted = linkedMapOf<String, Pair<ChannelSubscription, Int>>()
                h.filter { it.channelUrl.isNotBlank() }.forEach { video ->
                    val weight = if (canonicalVideoUrl(video.videoUrl) in liked) 2 else if (video.viewedAt > 0) 1 else 0
                    if (weight > (weighted[video.channelUrl]?.second ?: 0))
                        weighted[video.channelUrl] = ChannelSubscription(video.channelUrl, video.channelName, 0) to weight
                }
                subscriptions.forEach { weighted[it.channelUrl] = it to 3 }
                weighted.values.sortedByDescending { it.second }.take(8).map { it.first } to refresh
            }.distinctUntilChanged().collectLatest { (channels, _) ->
                loading = videos.isEmpty()
                refreshing = true
                error = null
                try {
                    if (channels.isEmpty()) {
                        videos = FeedSource.trending().distinctBy { canonicalVideoUrl(it.id) }
                        cache.save(videos)
                    } else {
                        val results = mutableListOf<List<VideoItem>>()
                        var failures = 0
                        channels.chunked(3).forEach { batch ->
                            val batchResults = coroutineScope {
                                batch.map { channel -> async {
                                    try { FeedSource.channelVideos(channel) }
                                    catch (e: CancellationException) { throw e }
                                    catch (_: Exception) { null }
                                } }.awaitAll()
                            }
                            failures += batchResults.count { it == null }
                            results.addAll(batchResults.filterNotNull())
                        }
                        videos = mixFeed(results)
                        if (videos.isNotEmpty()) cache.save(videos)
                        if (failures > 0) error = "No se pudieron cargar $failures canales. Puedes reintentar."
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { error = "No se pudo actualizar Inicio. Revisa tu conexión y vuelve a intentar." }
                finally { loading = false; refreshing = false }
            }
        }
    }

    fun refresh() { attemptedLegacy.clear(); refreshCounter.value++ }
}

