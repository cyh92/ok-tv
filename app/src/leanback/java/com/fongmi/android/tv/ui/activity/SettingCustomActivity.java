package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivitySettingCustomBinding;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.ResUtil;

public class SettingCustomActivity extends BaseActivity {

    private ActivitySettingCustomBinding mBinding;
    private String[] historyText = {"开启", "关闭"};
    private String[] homeUI;

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivitySettingCustomBinding.inflate(getLayoutInflater());
    }

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, SettingCustomActivity.class));
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        mBinding.homeUI.requestFocus();
        mBinding.homeHistoryText.setText(Setting.isHomeHistory() ? historyText[0] : historyText[1]);
        mBinding.autoStartText.setText(Setting.isAutoStart() ? "开启" : "关闭");
        mBinding.homeUIText.setText((homeUI = ResUtil.getStringArray(R.array.select_home_ui))[Setting.getHomeUI()]);
    }

    @Override
    protected void initEvent() {
        mBinding.homeHistory.setOnClickListener(this::setHomeHistory);
        mBinding.autoStart.setOnClickListener(this::setAutoStart);
        mBinding.homeUI.setOnClickListener(this::setHomeUI);
    }

    //首页UI
    private void setHomeUI(View view) {
        int index = Setting.getHomeUI();
        Setting.putHomeUI(index = index == homeUI.length - 1 ? 0 : ++index);
        mBinding.homeUIText.setText(homeUI[index]);
        RefreshEvent.home();
    }

    //设置开机自启动
    private void setAutoStart(View view) {
        Setting.putAutoStart(!Setting.isAutoStart());
        mBinding.autoStartText.setText(Setting.isAutoStart() ? "开启" : "关闭");
    }

    //设置首页"最近观看"显示/隐藏
    private void setHomeHistory(View view) {
        Setting.putHomeHistory(!Setting.isHomeHistory());
        mBinding.homeHistoryText.setText(Setting.isHomeHistory() ? historyText[0] : historyText[1]);
        RefreshEvent.history();
    }

}
