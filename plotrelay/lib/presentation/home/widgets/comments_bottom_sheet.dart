import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../../api.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/widgets/author_avatar.dart';

/// Modal bottom sheet for viewing and posting live PlotRelay comments.
class CommentsBottomSheet extends StatefulWidget {
  final PlotRelayApi api;
  final String panelId;
  final String panelTitle;
  final VoidCallback? onCommentAdded;

  const CommentsBottomSheet({
    super.key,
    required this.api,
    required this.panelId,
    required this.panelTitle,
    this.onCommentAdded,
  });

  static Future<void> show(
    BuildContext context, {
    required PlotRelayApi api,
    required String panelId,
    required String panelTitle,
    VoidCallback? onCommentAdded,
  }) {
    return showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      backgroundColor: Colors.transparent,
      builder: (ctx) => CommentsBottomSheet(
        api: api,
        panelId: panelId,
        panelTitle: panelTitle,
        onCommentAdded: onCommentAdded,
      ),
    );
  }

  @override
  State<CommentsBottomSheet> createState() => _CommentsBottomSheetState();
}

class _CommentsBottomSheetState extends State<CommentsBottomSheet> {
  final TextEditingController _commentController = TextEditingController();
  List<Json> _comments = [];
  bool _loading = true;
  bool _sending = false;
  Object? _error;

  @override
  void initState() {
    super.initState();
    _loadComments();
  }

  Future<void> _loadComments() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final rows = await widget.api.list('dashboards/${widget.panelId}/comments');
      if (mounted) {
        setState(() {
          _comments = rows;
          _loading = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _error = e;
          _loading = false;
        });
      }
    }
  }

  Future<void> _sendComment() async {
    final text = _commentController.text.trim();
    if (text.isEmpty || _sending) return;
    if (!widget.api.isAuthenticated) {
      Navigator.pop(context);
      context.go('/profile');
      showInfoSnack(context, 'Conecta tu wallet para comentar.');
      return;
    }

    setState(() => _sending = true);
    try {
      final inserted = await widget.api.request(
        'dashboards/${widget.panelId}/comments',
        method: 'POST',
        body: {'body': text},
      ) as Json;
      if (mounted) {
        setState(() {
          _comments.insert(0, {
            ...inserted,
            'name': inserted['name'] ?? widget.api.profile?['name'] ?? 'Tú',
          });
          _commentController.clear();
        });
        widget.onCommentAdded?.call();
      }
    } catch (e) {
      if (mounted) showErrorSnack(context, e);
    } finally {
      if (mounted) setState(() => _sending = false);
    }
  }

  String _formatDate(dynamic raw) {
    if (raw is! String) return 'ahora';
    final dt = DateTime.tryParse(raw)?.toLocal();
    if (dt == null) return 'ahora';
    final diff = DateTime.now().difference(dt);
    if (diff.inMinutes < 1) return 'ahora';
    if (diff.inHours < 1) return 'hace ${diff.inMinutes}m';
    if (diff.inDays < 1) return 'hace ${diff.inHours}h';
    return 'hace ${diff.inDays}d';
  }

  @override
  void dispose() {
    _commentController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final bottomInset = MediaQuery.of(context).viewInsets.bottom;

    return Container(
      height: MediaQuery.of(context).size.height * 0.75,
      decoration: const BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.vertical(top: Radius.circular(28)),
      ),
      child: Column(
        children: [
          Container(
            margin: const EdgeInsets.only(top: 12, bottom: 8),
            width: 36,
            height: 4,
            decoration: BoxDecoration(
              color: Colors.grey.shade300,
              borderRadius: BorderRadius.circular(2),
            ),
          ),
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 8),
            child: Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        'Comentarios (${_comments.length})',
                        style: const TextStyle(
                          fontSize: 16,
                          fontWeight: FontWeight.bold,
                          color: AppColors.charcoal,
                        ),
                      ),
                      Text(
                        widget.panelTitle,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(
                          fontSize: 12,
                          color: Colors.grey.shade500,
                        ),
                      ),
                    ],
                  ),
                ),
                IconButton(
                  icon: const Icon(Icons.close_rounded, size: 20),
                  onPressed: () => Navigator.pop(context),
                ),
              ],
            ),
          ),
          const Divider(height: 1),
          Expanded(
            child: _loading
                ? const Center(child: CircularProgressIndicator())
                : _error != null
                    ? Center(
                        child: OutlinedButton.icon(
                          onPressed: _loadComments,
                          icon: const Icon(Icons.refresh_rounded),
                          label: const Text('Reintentar'),
                        ),
                      )
                    : _comments.isEmpty
                        ? const Center(
                            child: Text(
                              'Aún no hay comentarios. ¡Sé el primero!',
                              style: TextStyle(color: Colors.grey),
                            ),
                          )
                        : ListView.separated(
                            padding: const EdgeInsets.all(16),
                            itemCount: _comments.length,
                            separatorBuilder: (_, _) =>
                                const SizedBox(height: 16),
                            itemBuilder: (context, index) {
                              final c = _comments[index];
                              final authorName =
                                  c['name'] as String? ?? 'Plotter';
                              return Row(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  AuthorAvatar(
                                    name: authorName,
                                    radius: 16,
                                    showRing: false,
                                  ),
                                  const SizedBox(width: 12),
                                  Expanded(
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        Row(
                                          children: [
                                            Text(
                                              authorName,
                                              style: const TextStyle(
                                                fontSize: 13,
                                                fontWeight: FontWeight.bold,
                                                color: AppColors.charcoal,
                                              ),
                                            ),
                                            const SizedBox(width: 8),
                                            Text(
                                              _formatDate(c['created']),
                                              style: TextStyle(
                                                fontSize: 11,
                                                color: Colors.grey.shade500,
                                              ),
                                            ),
                                          ],
                                        ),
                                        const SizedBox(height: 3),
                                        Text(
                                          c['body'] as String? ?? '',
                                          style: const TextStyle(
                                            fontSize: 13,
                                            color: AppColors.charcoal,
                                            height: 1.35,
                                          ),
                                        ),
                                      ],
                                    ),
                                  ),
                                ],
                              );
                            },
                          ),
          ),
          Container(
            padding: EdgeInsets.fromLTRB(16, 10, 16, 12 + bottomInset),
            decoration: BoxDecoration(
              color: Colors.white,
              border: Border(top: BorderSide(color: Colors.grey.shade200)),
            ),
            child: Row(
              children: [
                Expanded(
                  child: Container(
                    padding: const EdgeInsets.symmetric(horizontal: 16),
                    decoration: BoxDecoration(
                      color: const Color(0xFFF2F4F7),
                      borderRadius: BorderRadius.circular(24),
                    ),
                    child: TextField(
                      controller: _commentController,
                      maxLength: 1500,
                      decoration: const InputDecoration(
                        hintText: 'Añade un comentario...',
                        border: InputBorder.none,
                        enabledBorder: InputBorder.none,
                        focusedBorder: InputBorder.none,
                        filled: false,
                        counterText: '',
                        hintStyle: TextStyle(fontSize: 13, color: Colors.grey),
                      ),
                      onSubmitted: (_) => _sendComment(),
                    ),
                  ),
                ),
                const SizedBox(width: 8),
                IconButton(
                  icon: _sending
                      ? const SizedBox(
                          width: 18,
                          height: 18,
                          child: CircularProgressIndicator(strokeWidth: 2),
                        )
                      : const Icon(Icons.send_rounded, color: AppColors.charcoal),
                  onPressed: _sending ? null : _sendComment,
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
