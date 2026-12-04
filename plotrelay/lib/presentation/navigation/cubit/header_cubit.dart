import 'package:flutter_bloc/flutter_bloc.dart';

enum SavedOrder { newest, oldest, title }

typedef HeaderState = ({SavedOrder savedOrder, bool onlyMine});

class HeaderCubit extends Cubit<HeaderState> {
  HeaderCubit() : super((savedOrder: SavedOrder.newest, onlyMine: false));

  void setSavedOrder(SavedOrder order) =>
      emit((savedOrder: order, onlyMine: state.onlyMine));

  void toggleOnlyMine() =>
      emit((savedOrder: state.savedOrder, onlyMine: !state.onlyMine));
}
