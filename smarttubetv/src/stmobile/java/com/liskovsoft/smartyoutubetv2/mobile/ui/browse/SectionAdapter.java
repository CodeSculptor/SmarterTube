package com.liskovsoft.smartyoutubetv2.mobile.ui.browse;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.liskovsoft.smartyoutubetv2.common.app.models.data.BrowseSection;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Drawer list of {@link BrowseSection}s (Home, Subscriptions, History, ...).
 */
class SectionAdapter extends RecyclerView.Adapter<SectionAdapter.ViewHolder> {
    interface OnSectionAction {
        void onSection(BrowseSection section);
    }

    interface OnSectionMove {
        void onMove(int sectionId, int targetSectionId);
    }

    private final OnSectionAction mClick;
    private final List<BrowseSection> mSections = new ArrayList<>();
    private int mSelectedId = -1;

    SectionAdapter(OnSectionAction click) {
        mClick = click;
    }

    void add(int index, BrowseSection section) {
        for (int i = 0; i < mSections.size(); i++) {
            if (mSections.get(i).getId() == section.getId()) {
                mSections.remove(i);
                break;
            }
        }
        if (index < 0 || index > mSections.size()) {
            mSections.add(section);
        } else {
            mSections.add(index, section);
        }
        notifyDataSetChanged();
    }

    void remove(BrowseSection section) {
        if (section == null) {
            return;
        }
        for (int i = 0; i < mSections.size(); i++) {
            if (mSections.get(i).getId() == section.getId()) {
                mSections.remove(i);
                notifyDataSetChanged();
                return;
            }
        }
    }

    void clear() {
        mSections.clear();
        notifyDataSetChanged();
    }

    BrowseSection getItem(int index) {
        return mSections.get(index);
    }

    int indexOf(BrowseSection section) {
        if (section == null) {
            return -1;
        }
        for (int i = 0; i < mSections.size(); i++) {
            if (mSections.get(i).getId() == section.getId()) {
                return i;
            }
        }
        return -1;
    }

    void setSelected(BrowseSection section) {
        mSelectedId = section != null ? section.getId() : -1;
        notifyDataSetChanged();
    }

    /** Settings (hidden, pinned in the footer) and error entries are not part of the saved order. */
    private boolean isMovable(int position) {
        if (position < 0 || position >= mSections.size()) {
            return false;
        }
        int type = mSections.get(position).getType();
        return type != BrowseSection.TYPE_SETTINGS_GRID && type != BrowseSection.TYPE_ERROR;
    }

    /** Touch and hold a row, then drag it to reorder the menu (#137). */
    void enableReorder(RecyclerView list, OnSectionMove onMove) {
        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
                return isMovable(holder.getAdapterPosition()) ? super.getMovementFlags(recyclerView, holder) : 0;
            }

            @Override
            public boolean canDropOver(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder current,
                                       @NonNull RecyclerView.ViewHolder target) {
                return isMovable(target.getAdapterPosition());
            }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder,
                                  @NonNull RecyclerView.ViewHolder target) {
                int from = holder.getAdapterPosition();
                int to = target.getAdapterPosition();
                if (!isMovable(from) || !isMovable(to)) {
                    return false;
                }
                int sectionId = mSections.get(from).getId();
                int targetId = mSections.get(to).getId();
                mSections.add(to, mSections.remove(from));
                notifyItemMoved(from, to);
                onMove.onMove(sectionId, targetId);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
                // Swiping is not enabled.
            }

            @Override
            public void onSelectedChanged(@Nullable RecyclerView.ViewHolder holder, int actionState) {
                super.onSelectedChanged(holder, actionState);
                if (holder != null && actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                    // Opaque while lifted, so the rows passing underneath don't show through.
                    holder.itemView.setBackgroundColor(ContextCompat.getColor(
                            holder.itemView.getContext(), R.color.mobile_surface));
                }
            }

            @Override
            public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder holder) {
                super.clearView(recyclerView, holder);
                int position = holder.getAdapterPosition();
                if (position != RecyclerView.NO_POSITION) {
                    notifyItemChanged(position); // restore the normal / selected background
                }
            }
        }).attachToRecyclerView(list);
    }

    @Override
    public int getItemCount() {
        return mSections.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.mobile_section_item, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        BrowseSection section = mSections.get(position);
        // Settings is pinned in the drawer footer instead. The section stays in the list so that
        // the presenter's section indexes still line up.
        boolean hidden = section.getType() == BrowseSection.TYPE_SETTINGS_GRID;
        ViewGroup.LayoutParams params = holder.itemView.getLayoutParams();
        params.height = hidden ? 0 : holder.itemView.getResources()
                .getDimensionPixelSize(R.dimen.mobile_section_row_height);
        holder.itemView.setLayoutParams(params);
        holder.itemView.setVisibility(hidden ? View.GONE : View.VISIBLE);

        holder.title.setText(section.getTitle());

        if (section.getResId() > 0) {
            holder.icon.setImageResource(section.getResId());
            holder.icon.setVisibility(View.VISIBLE);
        } else {
            holder.icon.setVisibility(View.INVISIBLE);
        }

        boolean selected = section.getId() == mSelectedId;
        holder.itemView.setSelected(selected);
        holder.itemView.setBackgroundColor(selected
                ? ContextCompat.getColor(holder.itemView.getContext(), R.color.mobile_drawer_selected)
                : Color.TRANSPARENT);

        holder.itemView.setOnClickListener(v -> {
            if (mClick != null) {
                mClick.onSection(section);
            }
        });
        // The long press starts a drag; consume it so lifting the finger doesn't also open the row.
        holder.itemView.setOnLongClickListener(v -> isMovable(holder.getAdapterPosition()));
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView title;

        ViewHolder(View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.section_icon);
            title = itemView.findViewById(R.id.section_title);
        }
    }
}
