package app.organicmaps.widget.placepage;

import android.content.Context;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import androidx.lifecycle.ViewModelProvider;
import app.organicmaps.R;
import app.organicmaps.sdk.routing.RoutingController;
import app.organicmaps.util.Motion;
import app.organicmaps.util.ThemeUtils;
import app.organicmaps.util.WindowInsetUtils.PaddingInsetsListener;
import app.organicmaps.util.bottomsheet.MenuBottomSheetFragment;
import com.google.android.material.button.MaterialButton;
import java.util.ArrayList;
import java.util.List;

public final class PlacePageButtons extends Fragment implements Observer<List<PlacePageButtons.ButtonType>>
{
  public static final String PLACEPAGE_MORE_MENU_ID = "PLACEPAGE_MORE_MENU_BOTTOM_SHEET";
  private int mMaxButtons;

  private PlacePageButtonClickListener mItemListener;
  private LinearLayout mButtonsContainer;
  private PlacePageViewModel mViewModel;

  @Nullable
  @Override
  public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                           @Nullable Bundle savedInstanceState)
  {
    mViewModel = new ViewModelProvider(requireActivity()).get(PlacePageViewModel.class);
    return inflater.inflate(R.layout.pp_buttons_fragment, container, false);
  }

  @Override
  public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState)
  {
    super.onViewCreated(view, savedInstanceState);
    mButtonsContainer = view.findViewById(R.id.container);
    // Only bottom padding is required for the place-page buttons row.
    ViewCompat.setOnApplyWindowInsetsListener(
        view, PaddingInsetsListener.onlyBottom(WindowInsetsCompat.Type.systemBars()
                                               | WindowInsetsCompat.Type.displayCutout()));
    mMaxButtons = getResources().getInteger(R.integer.pp_buttons_max);

    Fragment parentFragment = getParentFragment();
    mItemListener = (PlacePageButtonClickListener) parentFragment;

    createButtons(mViewModel.getCurrentButtons().getValue());
  }

  @Override
  public void onStart()
  {
    super.onStart();
    mViewModel.getCurrentButtons().observe(requireActivity(), this);
  }

  @Override
  public void onStop()
  {
    super.onStop();
    mViewModel.getCurrentButtons().removeObserver(this);
  }

  private @NonNull List<PlacePageButton> collectButtons(List<PlacePageButtons.ButtonType> items)
  {
    List<PlacePageButton> res = new ArrayList<>();
    final int maxButtons = getMaxButtons(items, mMaxButtons);
    int count = items.size();
    if (items.size() > maxButtons)
      count = maxButtons - 1;

    for (int i = 0; i < count; i++)
      res.add(PlacePageButtonFactory.createButton(items.get(i), requireContext()));

    if (items.size() > maxButtons)
      res.add(PlacePageButtonFactory.createButton(ButtonType.MORE, requireContext()));
    return res;
  }

  private void showMoreBottomSheet()
  {
    MenuBottomSheetFragment.newInstance(PLACEPAGE_MORE_MENU_ID)
        .show(getParentFragmentManager(), PLACEPAGE_MORE_MENU_ID);
  }

  private void createButtons(@Nullable List<ButtonType> buttons)
  {
    if (buttons == null)
      return;
    final boolean needsStart = needsStart(RoutingController.get());
    List<PlacePageButton> shownButtons = collectButtons(buttons);
    mButtonsContainer.removeAllViews();
    boolean hasPrimary = false;
    for (PlacePageButton button : shownButtons)
    {
      final boolean primary = isPrimary(button.getType(), buttons, needsStart);
      hasPrimary |= primary;
      mButtonsContainer.addView(createButton(button, primary));
    }
    // Without a primary pill the round buttons are centered.
    mButtonsContainer.setGravity(hasPrimary ? Gravity.CENTER_VERTICAL : Gravity.CENTER);
    Motion.staggerIn(mButtonsContainer);
  }

  // A followed track has no route marks: its missing start point is not a step left to plan.
  @VisibleForTesting
  static boolean needsStart(@NonNull RoutingController routing)
  {
    return routing.isPlanning() && !routing.isFollowingTrack() && routing.getStartPoint() == null;
  }

  // A track page fits five actions like the iOS bar: Navigate joins the routing and track actions.
  static int getMaxButtons(@NonNull List<ButtonType> buttons, int defaultMax)
  {
    return buttons.contains(ButtonType.TRACK_NAVIGATE) ? defaultMax + 1 : defaultMax;
  }

  // The track actions in the iOS bar order. Navigate never falls into More: with it the bar fits
  // defaultMax + 1 actions (see getMaxButtons()), so index defaultMax - 1 is its last slot ahead of More.
  static void addTrackButtons(@NonNull List<ButtonType> buttons, int defaultMax, boolean stopAllowed,
                              boolean canNavigate)
  {
    buttons.add(ButtonType.ROUTE_FROM);
    if (stopAllowed)
      buttons.add(ButtonType.ROUTE_ADD);
    buttons.add(ButtonType.BOOKMARK_SAVE);
    buttons.add(ButtonType.ROUTE_TO);
    if (canNavigate)
      buttons.add(Math.min(buttons.size(), defaultMax - 1), ButtonType.TRACK_NAVIGATE);
    buttons.add(ButtonType.TRACK_DELETE);
  }

  @VisibleForTesting
  static boolean isPrimary(@NonNull ButtonType type, @NonNull List<ButtonType> buttons, boolean needsStart)
  {
    if (buttons.contains(ButtonType.TRACK_NAVIGATE))
      return type == ButtonType.TRACK_NAVIGATE;
    return switch (type)
    {
      case ROUTE_ADD, ROUTE_APPEND, ROUTE_REPLACE -> true;
      case ROUTE_FROM -> needsStart;
      case ROUTE_TO -> !needsStart && !buttons.contains(ButtonType.ROUTE_ADD);
      default -> false;
    };
  }

  private View createButton(@NonNull final PlacePageButton current, boolean isPrimary)
  {
    final Context context = requireContext();
    final LayoutInflater inflater = LayoutInflater.from(context);
    final MaterialButton button = (MaterialButton) inflater.inflate(
        isPrimary ? R.layout.place_page_button_primary : R.layout.place_page_button_round, mButtonsContainer, false);
    final String title = getString(current.getTitle());
    button.setIconResource(current.getIcon());
    if (isPrimary)
      button.setText(title);
    else
    {
      button.setContentDescription(title);
      TooltipCompat.setTooltipText(button, title);
      if (current.getType() == ButtonType.BOOKMARK_DELETE)
        button.setIconTint(ColorStateList.valueOf(ThemeUtils.getColor(context, R.attr.iconTintActive)));
    }
    button.setOnClickListener((view) -> {
      if (current.getType() == ButtonType.MORE)
        showMoreBottomSheet();
      else
        mItemListener.onPlacePageButtonClick(current.getType());
    });
    Motion.pressFeedback(button);
    return button;
  }

  @Override
  public void onChanged(List<ButtonType> buttonTypes)
  {
    createButtons(buttonTypes);
  }

  public enum ButtonType
  {
    BACK,
    BOOKMARK_SAVE,
    BOOKMARK_DELETE,
    TRACK_NAVIGATE,
    TRACK_DELETE,
    ROUTE_FROM,
    ROUTE_TO,
    ROUTE_REPLACE,
    ROUTE_ADD,
    ROUTE_APPEND,
    ROUTE_REMOVE,
    ROUTE_AVOID_TOLL,
    ROUTE_AVOID_FERRY,
    ROUTE_AVOID_UNPAVED,
    ROUTE_AVOID_STEPS,
    ROUTE_AVOID_DIFFICULT_TRAILS,
    TRACK_RECORDING_SAVE,
    TRACK_RECORDING_DELETE,
    MORE
  }

  public interface PlacePageButtonClickListener
  {
    void onPlacePageButtonClick(ButtonType item);
  }
}
