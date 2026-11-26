package org.telegram.ui.AlightGram;

import static org.telegram.messenger.LocaleController.getString;

import android.view.View;

import org.telegram.messenger.R;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

/** "Внешний вид" → "Принудительный снег": on/off + count, speed and size of snowflakes. */
public class AlightGramSnowActivity extends UniversalFragment {

    private static final int ID_ENABLE = 1;

    @Override
    protected CharSequence getTitle() {
        return getString(R.string.AlightGramForceSnow);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asCheck(ID_ENABLE, getString(R.string.AlightGramEnableSnow)).setChecked(AlightGramConfig.forceSnow));
        items.add(UItem.asShadow(getString(R.string.AlightGramForceSnowInfo)));

        items.add(UItem.asHeader(getString(R.string.AlightGramSnowCount)));
        items.add(AlightGramAppearanceActivity.slider(
            AlightGramConfig.SNOW_COUNT_MIN, AlightGramConfig.snowCount, AlightGramConfig.SNOW_COUNT_MAX,
            String.valueOf(AlightGramConfig.SNOW_COUNT_MIN), String.valueOf(AlightGramConfig.SNOW_COUNT_MAX), true,
            AlightGramConfig::setSnowCount
        ));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.AlightGramSnowSpeed)));
        items.add(AlightGramAppearanceActivity.slider(
            0, AlightGramConfig.snowSpeed, AlightGramConfig.SNOW_LEVEL_MAX,
            getString(R.string.AlightGramStandard), getString(R.string.AlightGramFast), false,
            AlightGramConfig::setSnowSpeed
        ));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.AlightGramSnowSize)));
        items.add(AlightGramAppearanceActivity.slider(
            0, AlightGramConfig.snowSize, AlightGramConfig.SNOW_LEVEL_MAX,
            getString(R.string.AlightGramStandard), getString(R.string.AlightGramBig), false,
            AlightGramConfig::setSnowSize
        ));
        items.add(UItem.asShadow(null));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_ENABLE) {
            AlightGramConfig.setForceSnow(!AlightGramConfig.forceSnow);
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(AlightGramConfig.forceSnow);
            }
            if (actionBar != null) {
                actionBar.invalidate(); // the snow starts falling right here in the top panel
            }
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }
}
