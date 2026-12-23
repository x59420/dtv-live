package com.dtvg.glass

import android.content.Context
import dtv.mobile.model.Platform as UpPlatform
import dtv.mobile.model.Streamer as UpStreamer
import dtv.mobile.repo.android.AndroidDtvRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Bridge to the upstream repository layer (dtv_mobile AndroidDtvRepository, copied verbatim into this project). */
class PlatformApi(context: Context) {
    private val repo = AndroidDtvRepository(context)

    fun up(p: Platform): UpPlatform = when (p) {
        Platform.DOUYU -> UpPlatform.Douyu
        Platform.HUYA -> UpPlatform.Huya
        Platform.DOUYIN -> UpPlatform.Douyin
        Platform.BILIBILI -> UpPlatform.Bilibili
        Platform.KUAISHOU -> UpPlatform.Kuaishou
    }

    suspend fun fetchCategoryGroups(p: Platform): List<CategoryGroup> = withContext(Dispatchers.IO) {
        when (p) {
            Platform.DOUYU -> repo.fetchDouyuCategories().cate1List.map { c1 ->
                CategoryGroup(
                    c1.name,
                    c1.cate2List.map { c2 -> Category(c2.name, emptyList(), c2.id) },
                    c1.id,
                )
            }
            Platform.HUYA -> repo.fetchHuyaCategories().map { h ->
                CategoryGroup(h.name, h.cate2List.map { c2 -> Category(c2.name, emptyList(), c2.gid) })
            }
            Platform.BILIBILI -> repo.fetchBilibiliCategories().map { b ->
                CategoryGroup(b.name, b.cate2List.map { c2 -> Category(c2.name, emptyList(), c2.areaId.toString(), c2.parentAreaId.toString()) })
            }
            Platform.DOUYIN -> repo.fetchDouyinCategories().map { d ->
                CategoryGroup(d.name, d.cate2List.map { c2 -> Category(c2.name, emptyList(), c2.partition, c2.partitionType) })
            }
            Platform.KUAISHOU -> repo.fetchKuaishouCategories().map { k ->
                CategoryGroup(k.name, k.cate2List.map { c2 -> Category(c2.name, emptyList(), c2.id) })
            }
        }
    }

    suspend fun fetchRooms(p: Platform, group: CategoryGroup, cate: Category, sub: Category?, offset: Int = 0, limit: Int = 30): List<Streamer> = withContext(Dispatchers.IO) {
        val result: List<UpStreamer> = when (p) {
            Platform.DOUYU -> {
                if (sub != null && sub.id.startsWith("c3:")) {
                    repo.fetchDouyuLiveListByCate3(sub.id.removePrefix("c3:"), offset / limit, limit).items
                } else {
                    repo.fetchDouyuLiveListByCate2(cate.id, offset, limit).items
                }
            }
            Platform.HUYA -> repo.fetchHuyaLiveList(cate.id, offset / limit, limit).items
            Platform.BILIBILI -> repo.fetchBilibiliLiveList(cate.extra.toIntOrNull() ?: 0, cate.id.toIntOrNull() ?: 0, offset / limit, limit).items
            Platform.DOUYIN -> repo.fetchDouyinPartitionLiveList(cate.id, cate.extra, offset, limit, "").items
            Platform.KUAISHOU -> repo.fetchKuaishouLiveList(cate.id, offset / limit, limit).items
        }
        result.map { it.toUi() }
    }

    suspend fun fetchFollowedSnapshot(s: Streamer): Streamer? = withContext(Dispatchers.IO) {
        val up = UpStreamer(
            platform = up(s.platform), roomId = s.roomId, name = s.name, title = s.title,
            viewerText = s.viewer, avatarUrl = s.avatar, coverUrl = s.cover, isLive = s.isLive,
        )
        runCatching { repo.fetchFollowedStreamerSnapshot(up) }.getOrNull()?.toUi()
    }

    suspend fun search(p: Platform?, keyword: String): List<Streamer> = withContext(Dispatchers.IO) {
        val platforms = if (p == null) Platform.entries else listOf(p)
        // All-platform search queries every platform in parallel;
        // they are independent of each other.
        coroutineScope {
            platforms.map { pl ->
                async {
                    runCatching { repo.searchAnchors(up(pl), keyword) }
                        .getOrElse { emptyList() }
                        .map { it.toUi() }
                }
            }.flatMap { it.await() }.distinctBy { it.key }
        }
    }

    suspend fun fetchPlaybackOptions(p: Platform, roomId: String) = withContext(Dispatchers.IO) {
        runCatching { repo.fetchPlaybackOptions(up(p), roomId) }.getOrNull()
    }

    suspend fun resolvePlaybackWith(p: Platform, roomId: String, qualityId: String?, lineId: String?): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            repo.resolvePlayback(up(p), roomId = roomId, qualityId = qualityId, lineId = lineId).url
        }
    }

    suspend fun generateBilibiliQrCode() = withContext(Dispatchers.IO) {
        runCatching { repo.generateBilibiliQrCode() }.getOrNull()
    }

    suspend fun pollBilibiliQrCode(key: String) = withContext(Dispatchers.IO) {
        runCatching { repo.pollBilibiliQrCode(key) }.getOrNull()
    }

    suspend fun getBilibiliCookie(): String? = withContext(Dispatchers.IO) { runCatching { repo.getBilibiliCookie() }.getOrNull() }

    suspend fun saveBilibiliCookie(cookie: String) = withContext(Dispatchers.IO) {
        runCatching { repo.mergeBilibiliCookie(cookie) }
    }

    suspend fun clearBilibiliCookie() = withContext(Dispatchers.IO) {
        runCatching { repo.clearBilibiliCookie() }
    }

    suspend fun generateDouyuQrCode() = withContext(Dispatchers.IO) {
        runCatching { repo.generateDouyuQrCode() }.getOrNull()
    }

    suspend fun pollDouyuQrCode(code: String) = withContext(Dispatchers.IO) {
        runCatching { repo.pollDouyuQrCode(code) }.getOrNull()
    }

    suspend fun getDouyuCookie(): String? = withContext(Dispatchers.IO) { runCatching { repo.getDouyuCookie() }.getOrNull() }

    suspend fun getDouyuUserName(): String = withContext(Dispatchers.IO) { runCatching { repo.getDouyuUserName() }.getOrDefault("") }

    suspend fun clearDouyuCookie() = withContext(Dispatchers.IO) {
        runCatching { repo.clearDouyuCookie() }
    }

    suspend fun refreshDouyuCookie() = withContext(Dispatchers.IO) {
        runCatching { repo.refreshDouyuCookie() }
    }

    suspend fun getWebLoginCookie(p: Platform): String? = withContext(Dispatchers.IO) {
        runCatching { repo.getWebLoginCookie(up(p)) }.getOrNull()
    }

    suspend fun saveWebLoginCookie(p: Platform, cookie: String) = withContext(Dispatchers.IO) {
        runCatching { repo.saveWebLoginCookie(up(p), cookie) }
    }

    suspend fun clearWebLoginCookie(p: Platform) = withContext(Dispatchers.IO) {
        runCatching { repo.clearWebLoginCookie(up(p)) }
    }

    suspend fun fetchDouyuThreeCateList(cate2Id: String): List<Category> = withContext(Dispatchers.IO) {
        repo.fetchDouyuThreeCate(cate2Id).filter { it.id.isNotBlank() && it.name.isNotBlank() }
            .map { Category(it.name, emptyList(), "c3:" + it.id) }
    }

    /** Resolve the playable stream URL through the upstream repository (same path the upstream player uses). */
    suspend fun resolvePlaybackUrl(p: Platform, roomId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            repo.resolvePlayback(up(p), roomId = roomId, qualityId = null, lineId = null).url
        }.recoverCatching {
            when (p) {
                Platform.DOUYU -> repo.resolveDouyuStreamUrl(roomId)
                Platform.HUYA -> repo.resolveHuyaStreamUrl(roomId)
                Platform.BILIBILI -> repo.resolveBilibiliStreamUrl(roomId)
                Platform.DOUYIN -> repo.resolveDouyinStreamUrl(roomId)
                Platform.KUAISHOU -> repo.resolveKuaishouStreamUrl(roomId)
            }
        }
    }

    /** Send a danmaku (Bilibili/Douyu with login; others unsupported). */
    suspend fun sendDanmaku(p: Platform, roomId: String, text: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching { repo.sendDanmaku(up(p), roomId, text) }
        }

    /** Raw danmaku events (with phase/failure) for status UI and retry. */
    fun danmakuEvents(p: Platform, roomId: String): kotlinx.coroutines.flow.Flow<dtv.mobile.repo.DanmakuEvent> =
        repo.observeDanmaku(up(p), roomId)

}

private fun UpStreamer.toUi(): Streamer = Streamer(
    platform = when (platform) {
        UpPlatform.Douyu -> Platform.DOUYU
        UpPlatform.Huya -> Platform.HUYA
        UpPlatform.Douyin -> Platform.DOUYIN
        UpPlatform.Bilibili -> Platform.BILIBILI
        UpPlatform.Kuaishou -> Platform.KUAISHOU
        UpPlatform.Custom -> Platform.DOUYU
    },
    roomId = roomId,
    name = name,
    title = title,
    viewer = formatViewerText(viewerText),
    isLive = isLive,
    tag = "",
    avatar = avatarUrl,
    cover = coverUrl,
)
