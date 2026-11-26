package org.telegram.ui.AlightGram;

import static org.telegram.messenger.LocaleController.getString;

import android.view.View;

import org.telegram.messenger.R;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** One AlightGram settings category (Основные, Внешний вид, ...). Empty for now — add options to fillItems(). */
public class AlightGramCategoryActivity extends UniversalFragment {

    private final CharSequence title;

    public AlightGramCategoryActivity(CharSequence title) {
        this.title = title;
    }

    @Override
    protected CharSequence getTitle() {
        return title;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asShadow(getString(R.string.AlightGramCategoryEmpty)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
