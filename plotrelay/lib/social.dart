import 'package:flutter/material.dart';
import 'api.dart';
import 'panel.dart';
import 'wallet.dart';

void showError(BuildContext context, Object error) {
  ScaffoldMessenger.of(context).showSnackBar(
    SnackBar(
      content: Text(
        error is StateError
            ? error.message
            : 'No se pudo completar la acción. Inténtalo de nuevo.',
      ),
    ),
  );
}

class SocialShell extends StatefulWidget {
  const SocialShell({super.key, required this.api});
  final PlotRelayApi api;

  @override
  State<SocialShell> createState() => _SocialShellState();
}

class _SocialShellState extends State<SocialShell> {
  int tab = 0;
  int revision = 0;
  bool following = false;
  String query = '';
  static const titles = ['Feed', 'Explorar', 'Guardados', 'Perfil'];

  Future<void> compose() async {
    if (widget.api.profile == null) {
      setState(() => tab = 3);
      return;
    }
    final published = await Navigator.of(context).push<bool>(
      MaterialPageRoute(builder: (_) => PanelEditor(api: widget.api)),
    );
    if (published == true && mounted) {
      setState(() {
        tab = 0;
        following = false;
        revision++;
      });
    }
  }

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: widget.api,
    builder: (context, _) {
      final api = widget.api;
      final profile = api.profile;
      return Scaffold(
        appBar: AppBar(
          title: Row(
            children: [
              Icon(
                Icons.stacked_line_chart,
                color: Theme.of(context).colorScheme.primary,
              ),
              const SizedBox(width: 10),
              const Text(
                'PlotRelay',
                style: TextStyle(fontWeight: FontWeight.w800),
              ),
            ],
          ),
          actions: [
            IconButton(
              onPressed: compose,
              tooltip: 'Crear panel',
              icon: const Icon(Icons.add_circle_outline),
            ),
          ],
        ),
        body: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 680),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Padding(
                  padding: const EdgeInsets.fromLTRB(20, 12, 20, 16),
                  child: Text(
                    titles[tab],
                    style: Theme.of(context).textTheme.headlineLarge?.copyWith(
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                ),
                if (tab == 0 && profile != null)
                  Padding(
                    padding: const EdgeInsets.fromLTRB(20, 0, 20, 16),
                    child: Align(
                      alignment: Alignment.centerLeft,
                      child: SegmentedButton<bool>(
                        segments: const [
                          ButtonSegment(value: false, label: Text('Comunidad')),
                          ButtonSegment(value: true, label: Text('Siguiendo')),
                        ],
                        selected: {following},
                        onSelectionChanged: (value) =>
                            setState(() => following = value.first),
                      ),
                    ),
                  ),
                if (tab == 1)
                  Padding(
                    padding: const EdgeInsets.fromLTRB(20, 0, 20, 16),
                    child: TextField(
                      key: ValueKey(
                        query.isEmpty ? 'search-initial' : 'search-results',
                      ),
                      maxLength: 100,
                      decoration: const InputDecoration(
                        labelText: 'Buscar por título o autor',
                        prefixIcon: Icon(Icons.search),
                        counterText: '',
                      ),
                      onSubmitted: (value) =>
                          setState(() => query = value.trim()),
                    ),
                  ),
                Expanded(
                  child: switch (tab) {
                    3 =>
                      profile == null
                          ? WalletEntry(api: api)
                          : ProfileView(
                              api: api,
                              id: profile['id'] as String,
                              own: true,
                            ),
                    2 when profile == null => const Center(
                      child: Text('Conecta tu wallet para ver tus guardados.'),
                    ),
                    _ => PostList(
                      key: ValueKey((
                        tab,
                        query,
                        following,
                        profile?['id'],
                        revision,
                      )),
                      api: api,
                      path: 'feed',
                      query: {
                        if (tab == 1 && query.isNotEmpty) 'q': query,
                        'scope': tab == 2
                            ? 'saved'
                            : tab == 0 && profile != null && following
                            ? 'following'
                            : 'all',
                      },
                      connect: () => setState(() => tab = 3),
                    ),
                  },
                ),
              ],
            ),
          ),
        ),
        bottomNavigationBar: NavigationBar(
          selectedIndex: tab,
          onDestinationSelected: (index) => setState(() => tab = index),
          destinations: const [
            NavigationDestination(
              icon: Icon(Icons.dynamic_feed_outlined),
              label: 'Feed',
            ),
            NavigationDestination(icon: Icon(Icons.search), label: 'Explorar'),
            NavigationDestination(
              icon: Icon(Icons.bookmark_border),
              label: 'Guardados',
            ),
            NavigationDestination(
              icon: Icon(Icons.person_outline),
              label: 'Perfil',
            ),
          ],
        ),
      );
    },
  );
}

class WalletEntry extends StatefulWidget {
  const WalletEntry({super.key, required this.api});
  final PlotRelayApi api;

  @override
  State<WalletEntry> createState() => _WalletEntryState();
}

class _WalletEntryState extends State<WalletEntry> {
  bool busy = false;
  Future<void> connect(bool ethereum) async {
    setState(() => busy = true);
    try {
      await connectWallet(widget.api, ethereum: ethereum);
    } catch (error) {
      if (mounted) showError(context, error);
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Center(
    child: Padding(
      padding: const EdgeInsets.all(24),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const Icon(Icons.account_balance_wallet_outlined, size: 40),
          const SizedBox(height: 16),
          Text(
            'Conecta tu wallet',
            style: Theme.of(context).textTheme.titleLarge,
          ),
          const SizedBox(height: 10),
          Text(
            walletAvailable
                ? 'Firma un mensaje para crear tu perfil o volver a entrar.'
                : 'La conexión de wallets está disponible en PlotRelay Web.',
            textAlign: TextAlign.center,
          ),
          if (walletAvailable) ...[
            const SizedBox(height: 16),
            FilledButton(
              onPressed: busy ? null : () => connect(false),
              child: const Text('Entrar con Phantom'),
            ),
            OutlinedButton(
              onPressed: busy ? null : () => connect(true),
              child: const Text('Entrar con MetaMask'),
            ),
          ],
        ],
      ),
    ),
  );
}

class PostList extends StatefulWidget {
  const PostList({
    super.key,
    required this.api,
    required this.path,
    this.query = const {},
    this.connect,
  });
  final PlotRelayApi api;
  final String path;
  final Map<String, String> query;
  final VoidCallback? connect;

  @override
  State<PostList> createState() => _PostListState();
}

class _PostListState extends State<PostList> {
  late Future<List<Json>> rows = fetch();
  int offset = 0;
  Future<List<Json>> fetch() =>
      widget.api.list(widget.path, {...widget.query, 'offset': '$offset'});
  void reload([int? page]) => setState(() {
    offset = page ?? offset;
    rows = fetch();
  });

  @override
  Widget build(BuildContext context) => FutureBuilder(
    future: rows,
    builder: (context, snap) {
      if (snap.connectionState != ConnectionState.done) {
        return const Center(child: CircularProgressIndicator());
      }
      if (snap.hasError) {
        return Center(
          child: OutlinedButton.icon(
            onPressed: reload,
            icon: const Icon(Icons.refresh),
            label: const Text('No se pudo cargar · Reintentar'),
          ),
        );
      }
      final cards = snap.data ?? [];
      return RefreshIndicator(
        onRefresh: () async {
          reload(0);
          try {
            await rows;
          } catch (_) {}
        },
        child: ListView(
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 24),
          physics: const AlwaysScrollableScrollPhysics(),
          children: [
            if (cards.isEmpty)
              const Padding(
                padding: EdgeInsets.symmetric(vertical: 48),
                child: Center(child: Text('Todavía no hay paneles aquí.')),
              ),
            for (final post in cards)
              Padding(
                padding: const EdgeInsets.only(bottom: 16),
                child: PostCard(
                  api: widget.api,
                  post: post,
                  onChange: reload,
                  connect: widget.connect,
                ),
              ),
            if (offset > 0 || cards.length == 30)
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  TextButton(
                    onPressed: offset > 0 ? () => reload(offset - 30) : null,
                    child: const Text('Anterior'),
                  ),
                  TextButton(
                    onPressed: cards.length == 30
                        ? () => reload(offset + 30)
                        : null,
                    child: const Text('Siguiente'),
                  ),
                ],
              ),
          ],
        ),
      );
    },
  );
}

class ProfileView extends StatefulWidget {
  const ProfileView({
    super.key,
    required this.api,
    required this.id,
    this.own = false,
  });
  final PlotRelayApi api;
  final String id;
  final bool own;
  @override
  State<ProfileView> createState() => _ProfileViewState();
}

class _ProfileViewState extends State<ProfileView> {
  late Future<dynamic> profile = widget.api.request('profiles/${widget.id}');
  void reload() =>
      setState(() => profile = widget.api.request('profiles/${widget.id}'));

  Future<void> edit(Json data) async {
    final result = await showDialog<Json>(
      context: context,
      builder: (_) => _ProfileForm(data),
    );
    if (result == null || !mounted) return;
    try {
      await widget.api.request('me', method: 'PATCH', body: result);
      if (mounted) reload();
    } catch (error) {
      if (mounted) showError(context, error);
    }
  }

  @override
  Widget build(BuildContext context) => FutureBuilder(
    future: profile,
    builder: (context, snap) {
      if (snap.connectionState != ConnectionState.done) {
        return const Center(child: CircularProgressIndicator());
      }
      if (snap.hasError) {
        return Center(
          child: OutlinedButton(
            onPressed: reload,
            child: const Text('Reintentar'),
          ),
        );
      }
      final data = snap.data as Json;
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Padding(
            padding: const EdgeInsets.fromLTRB(20, 0, 20, 20),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  children: [
                    const CircleAvatar(
                      radius: 24,
                      child: Icon(Icons.person_outline),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Text(
                        data['name'] as String,
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                    ),
                  ],
                ),
                if ((data['bio'] as String).isNotEmpty)
                  Padding(
                    padding: const EdgeInsets.only(top: 12),
                    child: Text(data['bio'] as String),
                  ),
                const SizedBox(height: 12),
                Text(
                  '${data['followers']} seguidores   ·   ${data['following']} siguiendo',
                ),
                if (widget.own)
                  Wrap(
                    spacing: 8,
                    children: [
                      OutlinedButton(
                        onPressed: () => edit(data),
                        child: const Text('Editar perfil'),
                      ),
                      TextButton(
                        onPressed: () async {
                          try {
                            await widget.api.logout();
                          } catch (e) {
                            if (context.mounted) showError(context, e);
                          }
                        },
                        child: const Text('Cerrar sesión'),
                      ),
                    ],
                  )
                else if (widget.api.profile != null &&
                    widget.api.profile?['id'] != widget.id)
                  Wrap(
                    spacing: 8,
                    children: [
                      for (final (label, method) in [
                        ('Seguir', 'PUT'),
                        ('Dejar de seguir', 'DELETE'),
                      ])
                        TextButton(
                          onPressed: () async {
                            try {
                              await widget.api.request(
                                'profiles/${widget.id}/follow',
                                method: method,
                              );
                              if (mounted) reload();
                            } catch (e) {
                              if (context.mounted) showError(context, e);
                            }
                          },
                          child: Text(label),
                        ),
                    ],
                  ),
              ],
            ),
          ),
          Expanded(
            child: PostList(
              api: widget.api,
              path: 'profiles/${widget.id}/posts',
            ),
          ),
        ],
      );
    },
  );
}

class _ProfileForm extends StatefulWidget {
  const _ProfileForm(this.data);
  final Json data;
  @override
  State<_ProfileForm> createState() => _ProfileFormState();
}

class _ProfileFormState extends State<_ProfileForm> {
  late final name = TextEditingController(text: widget.data['name'] as String);
  late final bio = TextEditingController(text: widget.data['bio'] as String);
  @override
  void dispose() {
    name.dispose();
    bio.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => AlertDialog(
    title: const Text('Editar perfil'),
    content: Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        TextField(
          controller: name,
          maxLength: 60,
          decoration: const InputDecoration(labelText: 'Nombre'),
        ),
        TextField(
          controller: bio,
          maxLength: 300,
          decoration: const InputDecoration(labelText: 'Bio'),
        ),
      ],
    ),
    actions: [
      TextButton(
        onPressed: () => Navigator.pop(context),
        child: const Text('Cancelar'),
      ),
      FilledButton(
        onPressed: () {
          if (name.text.trim().isNotEmpty) {
            Navigator.pop(context, {
              'name': name.text.trim(),
              'bio': bio.text.trim(),
            });
          }
        },
        child: const Text('Guardar'),
      ),
    ],
  );
}
