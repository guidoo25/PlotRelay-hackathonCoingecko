import 'package:flutter/material.dart';
import 'package:flutter_bloc/flutter_bloc.dart';

/// Available modes for the dynamic mutating bottom navigation bar.
enum NavbarMode {
  normal,
  custom,
  share,
  action,
  bookmark,
  hidden,
}

/// State representation for the dynamic mutating bottom navigation bar.
class NavbarState {
  final int currentIndex;
  final NavbarMode mode;
  final String? title;
  final VoidCallback? onBackTap;
  final String? backRoute;
  final VoidCallback? trailingAction;
  final IconData? trailingIcon;
  final Widget? customWidget;
  final int unreadNotifications;
  final int unreadMessages;

  const NavbarState({
    this.currentIndex = 0,
    this.mode = NavbarMode.normal,
    this.title,
    this.onBackTap,
    this.backRoute,
    this.trailingAction,
    this.trailingIcon,
    this.customWidget,
    this.unreadNotifications = 0,
    this.unreadMessages = 0,
  });

  NavbarState copyWith({
    int? currentIndex,
    NavbarMode? mode,
    String? title,
    VoidCallback? onBackTap,
    String? backRoute,
    VoidCallback? trailingAction,
    IconData? trailingIcon,
    Widget? customWidget,
    int? unreadNotifications,
    int? unreadMessages,
    bool clearCustomWidget = false,
    bool clearActions = false,
  }) {
    return NavbarState(
      currentIndex: currentIndex ?? this.currentIndex,
      mode: mode ?? this.mode,
      title: clearActions ? null : (title ?? this.title),
      onBackTap: clearActions ? null : (onBackTap ?? this.onBackTap),
      backRoute: clearActions ? null : (backRoute ?? this.backRoute),
      trailingAction:
          clearActions ? null : (trailingAction ?? this.trailingAction),
      trailingIcon: clearActions ? null : (trailingIcon ?? this.trailingIcon),
      customWidget:
          clearCustomWidget ? null : (customWidget ?? this.customWidget),
      unreadNotifications: unreadNotifications ?? this.unreadNotifications,
      unreadMessages: unreadMessages ?? this.unreadMessages,
    );
  }
}

/// Cubit managing the dynamic bottom navigation bar state and mutations.
class NavbarCubit extends Cubit<NavbarState> {
  NavbarCubit() : super(const NavbarState());

  void setTabIndex(int index) {
    emit(
      state.copyWith(
        currentIndex: index,
        mode: NavbarMode.normal,
        clearActions: true,
        clearCustomWidget: true,
      ),
    );
  }

  void resetToNormal() {
    emit(
      state.copyWith(
        mode: NavbarMode.normal,
        clearActions: true,
        clearCustomWidget: true,
      ),
    );
  }

  void setCustomMode({
    String? title,
    VoidCallback? onBackTap,
    String? backRoute,
    VoidCallback? onTrailingTap,
    IconData? trailingIcon,
    Widget? customWidget,
    NavbarMode mode = NavbarMode.custom,
  }) {
    emit(
      NavbarState(
        currentIndex: state.currentIndex,
        mode: mode,
        title: title,
        onBackTap: onBackTap,
        backRoute: backRoute,
        trailingAction: onTrailingTap,
        trailingIcon: trailingIcon,
        customWidget: customWidget,
        unreadNotifications: state.unreadNotifications,
        unreadMessages: state.unreadMessages,
      ),
    );
  }

  void setShareMode({
    String? title,
    required VoidCallback onShare,
    VoidCallback? onBackTap,
    String? backRoute,
  }) {
    setCustomMode(
      mode: NavbarMode.share,
      title: title,
      trailingIcon: Icons.share_rounded,
      onTrailingTap: onShare,
      onBackTap: onBackTap,
      backRoute: backRoute,
    );
  }

  void setActionMode({
    String? title,
    required IconData icon,
    required VoidCallback onAction,
    VoidCallback? onBackTap,
    String? backRoute,
    Widget? customWidget,
  }) {
    setCustomMode(
      mode: NavbarMode.action,
      title: title,
      trailingIcon: icon,
      onTrailingTap: onAction,
      onBackTap: onBackTap,
      backRoute: backRoute,
      customWidget: customWidget,
    );
  }

  void hide() {
    emit(state.copyWith(mode: NavbarMode.hidden));
  }

  void show() {
    if (state.mode == NavbarMode.hidden) {
      emit(state.copyWith(mode: NavbarMode.normal));
    }
  }

  void setUnreadNotifications(int count) {
    emit(state.copyWith(unreadNotifications: count));
  }

  void setUnreadMessages(int count) {
    emit(state.copyWith(unreadMessages: count));
  }
}
