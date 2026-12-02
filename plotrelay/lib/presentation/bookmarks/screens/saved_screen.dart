import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';
import 'package:go_router/go_router.dart';

import '../../../api.dart';
import '../../../core/theme/app_colors.dart';
import '../../home/widgets/post_card.dart';
import '../../navigation/cubit/navbar_cubit.dart';

/// Bookmarks / Saved panels screen matching socialapp's SavedScreen.
class SavedScreen extends StatefulWidget {
  const SavedScreen({super.key, required this.api});

  final PlotRelayApi api;

  @override
  State<SavedScreen> createState() => _SavedScreenState();
}

class _SavedScreenState extends State<SavedScreen> {
  Future<List<Json>>? _savedFuture;

  @override
  void initState() {
    super.initState();
    widget.api.addListener(_onApiChanged);
    _loadIfSignedIn();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) {
        context.read<NavbarCubit>().setTabIndex(1);
      }
    });
  }

  @override
  void dispose() {
    widget.api.removeListener(_onApiChanged);
    super.dispose();
  }

  void _onApiChanged() {
    if (mounted) _loadIfSignedIn();
  }

  void _loadIfSignedIn() {
    if (!widget.api.isAuthenticated) {
      setState(() => _savedFuture = null);
      return;
    }
    setState(() {
      _savedFuture = widget.api.list('feed', {'scope': 'saved'});
    });
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.lightBackground,
      appBar: AppBar(
        title: const Text(
          'Guardados',
          style: TextStyle(
            fontWeight: FontWeight.bold,
            color: AppColors.charcoal,
          ),
        ),
        backgroundColor: Colors.white,
        elevation: 0,
        centerTitle: false,
      ),
      body: !widget.api.isAuthenticated
          ? Center(
              child: Padding(
                padding: const EdgeInsets.all(24),
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    const Icon(
                      Icons.bookmark_border_rounded,
                      size: 44,
                      color: AppColors.periwinkle,
                    ),
                    const SizedBox(height: 12),
                    const Text(
                      'Conecta tu wallet para ver tus guardados.',
                      textAlign: TextAlign.center,
                      style: TextStyle(
                        fontSize: 15,
                        fontWeight: FontWeight.w600,
                        color: AppColors.charcoal,
                      ),
                    ),
                    const SizedBox(height: 16),
                    FilledButton(
                      onPressed: () {
                        context.read<NavbarCubit>().setTabIndex(3);
                        context.go('/profile');
                      },
                      child: const Text('Ir a Perfil'),
                    ),
                  ],
                ),
              ),
            )
          : FutureBuilder<List<Json>>(
              future: _savedFuture,
              builder: (context, snap) {
                if (snap.connectionState != ConnectionState.done) {
                  return const Center(child: CircularProgressIndicator());
                }
                if (snap.hasError) {
                  return Center(
                    child: OutlinedButton.icon(
                      onPressed: _loadIfSignedIn,
                      icon: const Icon(Icons.refresh_rounded),
                      label: const Text('Reintentar'),
                    ),
                  );
                }
                final posts = snap.data ?? const <Json>[];
                if (posts.isEmpty) {
                  return RefreshIndicator(
                    onRefresh: () async => _loadIfSignedIn(),
                    child: ListView(
                      padding: const EdgeInsets.fromLTRB(16, 48, 16, 108),
                      children: [
                        Container(
                          padding: const EdgeInsets.all(24),
                          decoration: BoxDecoration(
                            color: Colors.white,
                            borderRadius: BorderRadius.circular(24),
                          ),
                          child: const Column(
                            children: [
                              Icon(
                                Icons.bookmark_outline_rounded,
                                size: 36,
                                color: AppColors.periwinkle,
                              ),
                              SizedBox(height: 10),
                              Text(
                                'Todavía no tienes paneles guardados.',
                                textAlign: TextAlign.center,
                                style: TextStyle(
                                  fontWeight: FontWeight.w600,
                                  color: AppColors.charcoal,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  );
                }
                return RefreshIndicator(
                  onRefresh: () async {
                    _loadIfSignedIn();
                    try {
                      await _savedFuture;
                    } catch (_) {}
                  },
                  child: ListView.builder(
                    padding: const EdgeInsets.fromLTRB(0, 12, 0, 108),
                    itemCount: posts.length,
                    itemBuilder: (context, index) => Center(
                      child: ConstrainedBox(
                        constraints: const BoxConstraints(maxWidth: 680),
                        child: PostCard(
                          api: widget.api,
                          post: posts[index],
                          onChange: _loadIfSignedIn,
                          showPinToHome: true,
                        ),
                      ),
                    ),
                  ),
                );
              },
            ),
    );
  }
}
