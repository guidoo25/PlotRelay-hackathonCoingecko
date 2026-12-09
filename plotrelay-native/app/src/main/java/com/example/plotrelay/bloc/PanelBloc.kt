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

    data class EditProfile(val name: String, val bio: String) : PanelEvent

    data class Draft(val spec: JSONObject, val title: String) : PanelEvent

    data class Remix(val post: JSONObject) : PanelEvent

    data object Publish : PanelEvent

    data object Demo : PanelEvent

    data object Logout : PanelEvent
}

class PanelBloc(application: Application) : AndroidViewModel(application) {
    val repository = PanelRepository(application)
    private val mutable = MutableStateFlow(PanelState())
    val state = mutable.asStateFlow()
    private var loadJob: Job? = null
    private val demoPosts = mutableListOf<JSONObject>()
    private val demoSavedPosts = mutableListOf<JSONObject>()
    private val demoPublishedPosts = mutableListOf<JSONObject>()

    init {
        if (repository.token != null && !repository.isGuest)
            task {
                val me = repository.json("me")
                mutable.update { it.copy(profile = me, route = "home") }
                load("home", "")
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
        repository.isGuest = false
        repository.token = session.getString("token")
        mutable.update {
            it.copy(profile = session.getJSONObject("profile"), demo = false, route = "home")
        }
        load("home", "")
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

    private suspend fun fetchCommunityFeed(query: String): List<JSONObject> =
        repository.rows("feed?q=${PanelRepository.encode(query)}")

    private suspend fun load(tab: String, query: String) {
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
                if (s.demo) {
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
            mutable.update {
                it.copy(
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
        mutable.update { it.copy(publicWallet = wallet) }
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
                PanelEvent.Demo -> {
                    repository.ensureGuestSession()
                    ensureDemoFallbackPosts()
                    mutable.update {
                        it.copy(
                            demo = true,
                            homeFollowing = false,
                            profile =
                                JSONObject()
                                    .put("name", "Demo")
                                    .put("id", "demo")
                                    .put("bio", Intl.text(getApplication(), R.string.demo_bio))
                                    .put("demoBioResource", R.string.demo_bio),
                            tab = "home",
                            route = "home",
                        )
                    }
                    load("home", "")
                }
                PanelEvent.Logout -> {
                    runCatching { repository.request("auth/session", "DELETE") }
                    repository.token = null
                    repository.isGuest = false
                    demoSavedPosts.clear()
                    demoPublishedPosts.clear()
                    mutable.value = PanelState()
                }
                is PanelEvent.Open -> {
                    val isUuid = runCatching { java.util.UUID.fromString(event.id) }.isSuccess
                    val post =
                        demoPosts.firstOrNull { s.demo && it.optString("id") == event.id }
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
                    if (!s.demo)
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
                    if (s.demo && event.kind == "save") {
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
                        if (s.demo) JSONObject().put("name", "Demo").put("body", event.body)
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
                    repository.request(
                        "profiles/${event.profile.getString("id")}/follow",
                        if (event.profile.optBoolean("isFollowing")) "DELETE" else "PUT",
                    )
                    mutable.update {
                        it.copy(
                            viewedProfile =
                                event.profile
                                    .copyJson()
                                    .put("isFollowing", !event.profile.optBoolean("isFollowing"))
                        )
                    }
                }
                is PanelEvent.EditProfile -> {
                    val body = JSONObject().put("name", event.name).put("bio", event.bio)
                    val me =
                        if (s.demo)
                            s.profile!!.copyJson().put("name", event.name).put("bio", event.bio)
                        else repository.request("me", "PATCH", body) as JSONObject
                    mutable.update { it.copy(profile = me) }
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
                PanelEvent.Publish -> {
                    check(s.draftTitle.isNotBlank()) { Intl.text(getApplication(),R.string.add_title) }
                    val body = JSONObject().put("title", s.draftTitle).put("spec", s.draft)
                    val post =
                        if (s.demo)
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
                            repository.request(
                                "dashboards/${draft.getString("id")}/publish",
                                "POST",
                            ) as JSONObject
                        }
                    if (s.demo) demoPublishedPosts.add(0, post)
                    mutable.update { it.copy(tab = "home", route = "home", homeFollowing = false, selected = null) }
                    load("home", "")
                }
                else -> Unit
            }
        }
    }
}
