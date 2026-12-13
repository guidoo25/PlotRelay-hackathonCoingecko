package com.example.plotrelay

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

// Screens emit events and observe immutable snapshots, following the Flutter BLoC flow.
data class PanelState(
    val route: String = "login",
    val tab: String = "home",
    val busy: Boolean = false,
    val error: String? = null,
    val profile: JSONObject? = null,
    val posts: List<JSONObject> = emptyList(),
    val communityPosts: List<JSONObject> = emptyList(),
    val pools: List<JSONObject> = emptyList(),
    val selected: JSONObject? = null,
    val comments: List<JSONObject> = emptyList(),
    val viewedProfile: JSONObject? = null,
    val draft: JSONObject = PanelRepository.starter(),
    val draftTitle: String = "",
    val demo: Boolean = false,
    val offlineDemo: Boolean = false,
    val previewWallet: String? = null,
    val refreshingFeed: Boolean = false,
    val feedRevision: Long = 0,
    val homeFollowing: Boolean = false,
    val publicWallet: JSONObject? = null,
)

sealed interface PanelEvent {
    data class Navigate(val route: String) : PanelEvent

    data class Load(val tab: String, val query: String = "") : PanelEvent

    data class Open(val id: String) : PanelEvent

    data class React(val post: JSONObject, val kind: String) : PanelEvent

    data class Comments(val post: JSONObject) : PanelEvent

    data class Comment(val body: String) : PanelEvent

    data class Profile(val id: String) : PanelEvent

    data class Follow(val profile: JSONObject) : PanelEvent

    data class EditProfile(
        val name: String,
        val bio: String,
        val avatarUrl: String? = null,
    ) : PanelEvent

    data class UploadAvatar(val avatarUrl: String) : PanelEvent

    data object RemoveAvatar : PanelEvent

    data class Draft(val spec: JSONObject, val title: String) : PanelEvent

    data class Remix(val post: JSONObject) : PanelEvent

    data object SaveDraft : PanelEvent

    data object Publish : PanelEvent

    data class Demo(val walletAddress: String = "") : PanelEvent

    data object Logout : PanelEvent
}

internal data class TestWalletPreset(val label: String, val address: String)

internal val PRESET_TEST_WALLETS = listOf(
    TestWalletPreset("xStock Trader", "4gtnFprfzM2CRtRZeh8BuscNFTKvkvF4Cfzb1uneuAJs"),
    TestWalletPreset("Stock & Stablecoin", "E9LBfA9FkqXnNF86WqN4fQJmDNUEevJruvGUJ1tPDA8E"),
    TestWalletPreset("Meme Degen Whale", "6QJzieMYfp7yr3EdrePaQoG3Ghxs2wM98xSLRu8Xh56U"),
)

internal fun isValidSolanaAddress(value: String): Boolean =
    value.trim().matches(Regex("[1-9A-HJ-NP-Za-km-z]{32,44}"))

class PanelBloc(application: Application) : AndroidViewModel(application) {
    internal val authenticator = WalletAuthenticator(application)
    val repository = PanelRepository(application)
    private val mutable = MutableStateFlow(PanelState())
    val state = mutable.asStateFlow()
    private var loadJob: Job? = null
    private val demoPosts = mutableListOf<JSONObject>()
    private val demoSavedPosts = mutableListOf<JSONObject>()
    private val demoPublishedPosts = mutableListOf<JSONObject>()

    init {
        val savedDemoWallet = repository.demoWallet?.takeIf(::isValidSolanaAddress)
        if (repository.token != null && !repository.isGuest) {
            repository.demoWallet = null
            repository.deviceSecret = null
            task {
                val me = runCatching { repository.json("me") }.getOrNull()
                if (me == null) {
                    repository.clearSession()
                    mutable.value = PanelState()
                } else {
                    mutable.value = PanelState(profile = me, demo = false, tab = "home", route = "home")
                    FcmTokenSync.registerCurrent(repository)
                    load("home", "")
                    preloadWallet(me.optString("wallet"), expectedDemo = false)
                }
            }
        } else if (repository.isGuest && (!repository.deviceSecret.isNullOrBlank() || savedDemoWallet != null)) {
            task { startDemo(savedDemoWallet.orEmpty()) }
        }
    }

    fun clearError() {
        mutable.update { it.copy(error = null) }
    }

    fun task(block: suspend () -> Unit) =
        viewModelScope.launch {
            mutable.update { it.copy(busy = true, error = null) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.update { it.copy(error = e.message ?: Intl.text(getApplication(),R.string.request_failed)) }
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }

    suspend fun authenticated(session: JSONObject) {
        loadJob?.cancel()
        val profile = session.getJSONObject("profile")
        repository.walletData.clear()
        repository.demoWallet = null
        repository.deviceSecret = null
        repository.isGuest = false
        repository.token = session.getString("token")
        viewModelScope.launch { CatalogPermissions.refresh(getApplication(), repository) }
        demoSavedPosts.clear()
        demoPublishedPosts.clear()
        mutable.value = PanelState(profile = profile, demo = false, offlineDemo = false, previewWallet = null, tab = "home", route = "home")
        FcmTokenSync.registerCurrent(repository)
        load("home", "")
        preloadWallet(profile.optString("wallet"), expectedDemo = false)
    }

    private fun preloadWallet(address: String, expectedDemo: Boolean) {
        val clean = address.trim()
        if (!isValidSolanaAddress(clean)) return
        viewModelScope.launch {
            val wallet = runCatching { repository.walletData.wallet(clean) }.getOrNull() ?: return@launch
            mutable.update { state ->
                val expectedAddress =
                    if (expectedDemo) state.previewWallet else state.profile?.optString("wallet")
                val matches =
                    state.route != "login" &&
                        state.demo == expectedDemo &&
                        expectedAddress == clean &&
                        state.publicWallet == null
                if (matches) state.copy(publicWallet = wallet) else state
            }
        }
    }

    private suspend fun startDemo(rawWallet: String) {
        loadJob?.cancel()
        val wallet = rawWallet.trim().takeIf(::isValidSolanaAddress)
        repository.walletData.clear()
        demoSavedPosts.clear()
        demoPublishedPosts.clear()
        repository.isGuest = true
        repository.demoWallet = wallet
        val session = runCatching { repository.ensureDeviceSession() }.getOrNull()
        val offlineDemo = session == null
        val profile =
            if (session != null) {
                session.getJSONObject("profile")
            } else {
                ensureDemoFallbackPosts()
                JSONObject()
                    .put("name", "Demo")
                    .put("id", "demo")
                    .put("bio", Intl.text(getApplication(), R.string.demo_bio))
                    .put("demoBioResource", R.string.demo_bio)
            }
        mutable.value =
            PanelState(
                demo = true,
                offlineDemo = offlineDemo,
                previewWallet = wallet,
                profile = profile,
                tab = "home",
                route = "home",
            )
        if (!offlineDemo) FcmTokenSync.registerCurrent(repository)
        load("home", "")
        if (wallet != null) preloadWallet(wallet, expectedDemo = true)
    }

    private fun ensureDemoFallbackPosts() {
        if (demoPosts.isEmpty()) {
            demoPosts.add(
                JSONObject()
                    .put("id", "demo-sol")
                    .put("title", "SOL / USDC · Pulso horario")
                    .put("author", JSONObject().put("name", "SolanaLab"))
                    .put("spec", PanelRepository.starter())
                    .put("saved", false)
            )
        }
        if (demoPosts.size == 1) {
            val first = demoPosts[0]
            first
                .put("title", "SOL / USDC · Pulso horario y liquidez profunda")
                .put("likeCount", 42)
                .put("demoTitleResource", R.string.demo_sol_title)
                .put("commentCount", 3)
            first
                .getJSONObject("spec")
                .getJSONArray("charts")
                .getJSONObject(0)
                .put(
                    "stickers",
                    JSONArray()
                        .put(
                            JSONObject()
                                .put("assetId", "flame-v1")
                                .put("x", 0.82)
                                .put("y", 0.24)
                        ),
                )
            listOf("Valeria.sol", "Guido").forEachIndexed { index, name ->
                demoPosts.add(
                    first
                        .copyJson()
                        .put("id", "demo-${index + 1}")
                        .put("author", JSONObject().put("name", name))
                        .put("saved", false)
                        .put("likeCount", 29 - index * 11)
                        .put("demoTitleResource", if (index == 0) R.string.demo_bonk_title else R.string.demo_jup_title)
                        .put(
                            "title",
                            if (index == 0)
                                "BONK Momentum · Volumen 24h vs Precio en Raydium"
                            else "JUP / SOL · Radar de acumulación DEX",
                        )
                )
            }
        }
    }

    private var lastFeedLoad = 0L

    fun refreshFeed(onResume: Boolean = false) {
        val current = mutable.value
        if (current.route != "home" || current.busy || current.refreshingFeed || loadJob?.isActive == true) return
        if (onResume && android.os.SystemClock.elapsedRealtime() - lastFeedLoad < 300_000L) return
        loadJob = task {
            mutable.update { it.copy(refreshingFeed = true) }
            try {
                repository.walletData.invalidateFeed()
                load("home", if (current.homeFollowing) "@following" else "", refresh = true)
            } finally {
                mutable.update { it.copy(refreshingFeed = false) }
            }
        }
    }

    private suspend fun fetchCommunityFeed(query: String): List<JSONObject> =
        repository.rows("feed?q=${PanelRepository.encode(query)}")

    private suspend fun load(tab: String, query: String, refresh: Boolean = false) {
        val s = mutable.value
        if (tab == "explore") {
            val data =
                repository.json(
                    if (query.isBlank()) "market/pools"
                    else "market/search?q=${PanelRepository.encode(query)}"
                )
            mutable.update { it.copy(pools = data.optJSONArray("data")?.objects().orEmpty()) }
        } else {
            val isCommunityFeed = tab == "home" && query != "@following"
            val posts =
                if (s.offlineDemo) {
                    when {
                        tab == "saved" -> demoSavedPosts.toList()
                        tab == "profile" -> demoPublishedPosts.toList()
                        query == "@following" -> emptyList()
                        else -> {
                            ensureDemoFallbackPosts()
                            val remote =
                                runCatching { fetchCommunityFeed(query) }
                                    .getOrElse { e ->
                                        if (e is CancellationException) throw e
                                        demoPosts.filter { it.optString("title").contains(query, true) }
                                    }
                            val local = demoPublishedPosts.filter { it.optString("title").contains(query, true) }
                            local + remote
                        }
                    }
                } else {
                    when (tab) {
                        "saved" -> repository.rows("feed?scope=saved")
                        "profile" -> repository.rows("profiles/${s.profile?.optString("id")}/posts")
                        else ->
                            if (query == "@following") repository.rows("feed?scope=following")
                            else fetchCommunityFeed(query)
                    }
                }
            if (tab == "home") lastFeedLoad = android.os.SystemClock.elapsedRealtime()
            mutable.update {
                it.copy(
                    feedRevision = if (refresh) it.feedRevision + 1 else it.feedRevision,
                    posts = posts,
                    communityPosts = if (isCommunityFeed && query.isBlank()) posts else it.communityPosts,
                )
            }
        }
    }

    suspend fun loadCommunity(query: String) {
        val posts = fetchCommunityFeed(query)
        mutable.update { it.copy(communityPosts = posts) }
    }

    fun usePublicWallet(wallet: JSONObject) {
        val address = wallet.optString("wallet_address").takeIf(::isValidSolanaAddress)
        mutable.update { state ->
            if (state.demo && address != null) repository.demoWallet = address
            state.copy(
                publicWallet = wallet,
                previewWallet = if (state.demo && address != null) address else state.previewWallet,
            )
        }
    }

    fun createDiscoveryPanel() {
        val draft = PanelRepository.discoveryStarter(CatalogPermissions.current)
        mutable.update { it.copy(route = "editor", selected = null, draft = draft, draftTitle = "") }
    }

    fun createPanelFromWallet(asset: JSONObject) {
        val chart = PanelRepository.starter().getJSONArray("charts").getJSONObject(0)
        chart.useWalletAsset(asset)
        dispatch(PanelEvent.Draft(JSONObject().put("charts", JSONArray().put(chart)),
            asset.optString("symbol")))
        dispatch(PanelEvent.Navigate("editor"))
    }

    fun dispatch(event: PanelEvent) {
        if (event is PanelEvent.Draft) {
            mutable.update { it.copy(draft = event.spec, draftTitle = event.title) }
            return
        }
        if (event is PanelEvent.Navigate) {
            mutable.update {
                it.copy(
                    route = event.route,
                    selected = if (event.route == "editor") null else it.selected,
                )
            }
            return
        }
        if (event is PanelEvent.Load) {
            loadJob?.cancel()
            mutable.update {
                it.copy(
                    tab = event.tab,
                    route = event.tab,
                    homeFollowing =
                        if (event.tab == "home") event.query == "@following"
                        else it.homeFollowing,
                )
            }
            loadJob = task { load(event.tab, event.query) }
            return
        }
        task {
            val s = mutable.value
            when (event) {
                is PanelEvent.Demo -> startDemo(event.walletAddress)
                PanelEvent.Logout -> {
                    authenticator.disconnect()
                    loadJob?.cancel()
                    runCatching { FcmTokenSync.unregisterCurrent(repository) }
                    runCatching { repository.request("auth/session", "DELETE") }
                    repository.clearSession()
                    demoSavedPosts.clear()
                    demoPublishedPosts.clear()
                    mutable.value = PanelState()
                }
                is PanelEvent.Open -> {
                    val isUuid = runCatching { java.util.UUID.fromString(event.id) }.isSuccess
                    val post =
                        demoPosts.firstOrNull { s.offlineDemo && it.optString("id") == event.id }
                            ?: if (!isUuid) {
                                WidgetPanels.findPanel(getApplication(), event.id)
                                    ?: demoPosts.firstOrNull { it.optString("id") == event.id }
                            } else {
                                runCatching { repository.json("dashboards/${event.id}") }.getOrElse { error ->
                                    WidgetPanels.findPanel(getApplication(), event.id) ?: throw error
                                }
                            }
                    if (post != null) {
                        mutable.update { it.copy(selected = post, route = "detail") }
                    }
                }
                is PanelEvent.React -> {
                    val post = event.post.copyJson()
                    val flag = if (event.kind == "like") "liked" else "saved"
                    val active = post.optBoolean(flag)
                    if (!s.offlineDemo)
                        repository.request(
                            "dashboards/${post.getString("id")}/actions/${event.kind}",
                            if (active) "DELETE" else "PUT",
                        )
                    post.put(flag, !active)
                    if (event.kind == "like")
                        post.put(
                            "likeCount",
                            (post.optInt("likeCount") + if (active) -1 else 1).coerceAtLeast(0),
                        )
                    val index =
                        demoPosts.indexOfFirst { it.optString("id") == post.optString("id") }
                    if (index >= 0) demoPosts[index] = post
                    val pubIndex =
                        demoPublishedPosts.indexOfFirst { it.optString("id") == post.optString("id") }
                    if (pubIndex >= 0) demoPublishedPosts[pubIndex] = post
                    if (s.offlineDemo && event.kind == "save") {
                        demoSavedPosts.removeAll { it.optString("id") == post.optString("id") }
                        if (!active) demoSavedPosts.add(0, post)
                    }
                    mutable.update {
                        it.copy(
                            posts =
                                it.posts.map { p ->
                                    if (p.optString("id") == post.optString("id")) post else p
                                },
                            communityPosts = it.communityPosts.map { p ->
                                if (p.optString("id") == post.optString("id")) post else p
                            },
                            selected =
                                if (it.selected?.optString("id") == post.optString("id")) post
                                else it.selected,
                        )
                    }
                }
                is PanelEvent.Comments -> {
                    val comments =
                        if (event.post.optString("id").startsWith("demo-")) emptyList()
                        else repository.rows("dashboards/${event.post.getString("id")}/comments")
                    mutable.update {
                        it.copy(selected = event.post, comments = comments, route = "comments")
                    }
                }
                is PanelEvent.Comment -> {
                    check(event.body.isNotBlank()) { Intl.text(getApplication(),R.string.write_comment) }
                    val comment =
                        if (s.offlineDemo) JSONObject().put("name", "Demo").put("body", event.body)
                        else
                            repository.request(
                                "dashboards/${s.selected!!.getString("id")}/comments",
                                "POST",
                                JSONObject().put("body", event.body),
                            ) as JSONObject
                    mutable.update { it.copy(comments = listOf(comment) + it.comments) }
                }
                is PanelEvent.Profile -> {
                    val profile = repository.json("profiles/${event.id}")
                    val posts = repository.rows("profiles/${event.id}/posts")
                    mutable.update {
                        it.copy(viewedProfile = profile, posts = posts, route = "user")
                    }
                }
                is PanelEvent.Follow -> {
                    val targetId = event.profile.getString("id")
                    val nextFollowing = !event.profile.optBoolean("isFollowing")
                    repository.request(
                        "profiles/$targetId/follow",
                        if (nextFollowing) "PUT" else "DELETE",
                    )
                    fun List<JSONObject>.withFollow(): List<JSONObject> = map { post ->
                        val author = post.optJSONObject("author")
                        if (author?.optString("id") == targetId) {
                            post.copyJson().put("author", author.copyJson().put("isFollowing", nextFollowing))
                        } else post
                    }
                    mutable.update {
                        it.copy(
                            viewedProfile =
                                if (it.viewedProfile?.optString("id") == targetId)
                                    it.viewedProfile.copyJson().put("isFollowing", nextFollowing)
                                else it.viewedProfile,
                            posts = it.posts.withFollow(),
                            communityPosts = it.communityPosts.withFollow(),
                        )
                    }
                }
                is PanelEvent.EditProfile -> {
                    val body = JSONObject().put("name", event.name).put("bio", event.bio)
                    if (event.avatarUrl != null) body.put("avatarUrl", event.avatarUrl)
                    val me =
                        if (s.offlineDemo) {
                            s.profile!!.copyJson().put("name", event.name).put("bio", event.bio).apply {
                                if (event.avatarUrl != null) put("avatarUrl", event.avatarUrl)
                            }
                        } else repository.request("me", "PATCH", body) as JSONObject
                    applyOwnProfile(me)
                }
                is PanelEvent.UploadAvatar -> {
                    val me =
                        if (s.offlineDemo) s.profile!!.copyJson().put("avatarUrl", event.avatarUrl)
                        else repository.request(
                            "me/avatar",
                            "POST",
                            JSONObject().put("avatarUrl", event.avatarUrl),
                        ) as JSONObject
                    applyOwnProfile(me)
                }
                PanelEvent.RemoveAvatar -> {
                    val me =
                        if (s.offlineDemo) s.profile!!.copyJson().put("avatarUrl", "")
                        else repository.request("me/avatar", "DELETE") as JSONObject
                    applyOwnProfile(me)
                }
                is PanelEvent.Remix ->
                    mutable.update {
                        it.copy(
                            draft = event.post.getJSONObject("spec").copyJson(),
                            draftTitle = if(event.post.has("demoTitleResource"))Intl.text(getApplication(),event.post.getInt("demoTitleResource")) else event.post.optString("title"),
                            selected = event.post,
                            route = "editor",
                        )
                    }
                PanelEvent.SaveDraft -> savePanel(s, publish = false)
                PanelEvent.Publish -> savePanel(s, publish = true)
                else -> Unit
            }
        }
    }

    private suspend fun savePanel(s: PanelState, publish: Boolean) {
        check(s.draftTitle.isNotBlank()) { Intl.text(getApplication(), R.string.add_title) }
        val spec = s.draft.copyJson()
        val carts = spec.optJSONArray("charts")?.objects().orEmpty().filter { it.optString("visualization") == CART }
        check(carts.all { chart -> chart.cartItems().isNotEmpty() && chart.cartItems().all { it.cartValid() } }) {
            Intl.text(getApplication(), R.string.cart_empty)
        }
        val targets = spec.optJSONArray("blocks")?.targetCharts().orEmpty() +
            spec.optJSONArray("charts")?.objects().orEmpty().filter { it.optString("visualization").isPriceTarget() }
        if (targets.isNotEmpty()) {
            targets.initializeTargets(repository.walletData)
            check(targets.all { it.hasTargetEntry() }) { Intl.text(getApplication(), R.string.target_missing_price) }
        }
        val body = JSONObject().put("title", s.draftTitle).put("spec", spec)
        val post =
            if (s.offlineDemo)
                body
                    .put("id", "demo-${System.currentTimeMillis()}")
                    .put("author", s.profile)
            else {
                val source = s.selected?.optString("id")
                val draft =
                    if (!source.isNullOrEmpty()) {
                        val remixed =
                            repository.request("dashboards/$source/remix", "POST")
                                as JSONObject
                        repository.request(
                            "dashboards/${remixed.getString("id")}",
                            "PUT",
                            body,
                        ) as JSONObject
                    } else repository.request("dashboards", "POST", body) as JSONObject
                if (publish) {
                    repository.request(
                        "dashboards/${draft.getString("id")}/publish",
                        "POST",
                    ) as JSONObject
                } else draft
            }
        if (s.offlineDemo) {
            if (publish) demoPublishedPosts.add(0, post)
            else demoSavedPosts.add(0, post)
        }
        val targetTab = if (publish) "home" else "saved"
        mutable.update { it.copy(tab = targetTab, route = targetTab, homeFollowing = false, selected = null) }
        load(targetTab, "")
    }

    private fun applyOwnProfile(me: JSONObject) {
        val myId = me.optString("id")
        val myName = me.optString("name")
        val myAvatar = me.optString("avatarUrl")
        fun List<JSONObject>.withUpdatedAuthor(): List<JSONObject> = map { post ->
            val author = post.optJSONObject("author")
            if (myId.isNotBlank() && author?.optString("id") == myId) {
                post.copyJson().put(
                    "author",
                    author.copyJson()
                        .put("name", myName)
                        .put("avatarUrl", myAvatar),
                )
            } else post
        }
        mutable.update {
            it.copy(
                profile = me,
                viewedProfile = if (it.viewedProfile?.optString("id") == myId) me else it.viewedProfile,
                posts = it.posts.withUpdatedAuthor(),
                communityPosts = it.communityPosts.withUpdatedAuthor(),
            )
        }
    }
}
