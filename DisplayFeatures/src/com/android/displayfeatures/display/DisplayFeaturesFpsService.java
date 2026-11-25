/*
 * Copyright (C) 2019 The OmniROM Project
 * Copyright (C) 2023-2025 cyberknight777
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.displayfeatures.display;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.os.UserHandle;
import android.service.dreams.DreamService;
import android.service.dreams.IDreamManager;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.util.Log;

import androidx.preference.PreferenceManager;

import java.io.BufferedReader;
import java.io.FileReader;
import java.lang.Math;

public class DisplayFeaturesFpsService extends Service {

    private FPSView mView;
    private Thread mCurFPSThread;
    private final String TAG = "DisplayFeaturesFpsService";
    private String mFps = null;

    private DisplayFeaturesConfig mConfig;
    private String mFpsPath;
    private WindowManager.LayoutParams mParams;
    private WindowManager mWindowManager;

    private IDreamManager mDreamManager;

    public DisplayFeaturesFpsService() {
        super();
    }

    private class FPSView extends View {
        private final Paint mOnlinePaint;
        private final float mAscent;
        private final int mMaxWidth;

        private int mNeededWidth;
        private int mNeededHeight;
        private boolean mDataAvail;

        private final Handler mCurFPSHandler = new Handler(Looper.getMainLooper()) {
            public void handleMessage(Message msg) {
                if (msg.obj == null) return;
                if (msg.what == 1) {
                    String msgData = (String) msg.obj;
                    msgData = msgData.substring(0, Math.min(msgData.length(), 9));
                    mFps = msgData;
                    mDataAvail = true;
                    updateDisplay();
                }
            }
        };

        FPSView(Context c) {
            super(c);
            final float density = c.getResources().getDisplayMetrics().density;
            final int paddingPx = Math.round(6 * density);
            setPadding(paddingPx, paddingPx, paddingPx, paddingPx);
            setBackgroundColor(Color.argb(0x80, 0, 0, 0));

            final int textSize = Math.round(12 * density);

            Typeface typeface = Typeface.create("monospace", Typeface.BOLD);

            mOnlinePaint = new Paint();
            mOnlinePaint.setTypeface(typeface);
            mOnlinePaint.setAntiAlias(true);
            mOnlinePaint.setTextSize(textSize);
            mOnlinePaint.setColor(Color.WHITE);
            mOnlinePaint.setShadowLayer(4.0f, 0.0f, 0.0f, Color.BLACK);

            mAscent = mOnlinePaint.ascent();

            final String maxWidthStr="fps: 120.0";
            mMaxWidth = (int) mOnlinePaint.measureText(maxWidthStr);

            updateDisplay();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            mCurFPSHandler.removeMessages(1);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            setMeasuredDimension(resolveSize(mNeededWidth, widthMeasureSpec),
                    resolveSize(mNeededHeight, heightMeasureSpec));
        }

        private String getFpsString() {
            return mFps;
        }

        @Override
        public void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!mDataAvail) {
                return;
            }
            final int LEFT = getWidth() - 1;
            final int y = getPaddingTop() - (int)mAscent;
            canvas.drawText(getFpsString(),
                    LEFT-getPaddingLeft()-mMaxWidth,
                    y - 1, mOnlinePaint);
        }

        void updateDisplay() {
            if (!mDataAvail) {
                return;
            }

            int neededWidth = getPaddingLeft() + getPaddingRight() + mMaxWidth;
            int neededHeight = getPaddingTop() + getPaddingBottom() + 40;
            if (neededWidth != mNeededWidth || neededHeight != mNeededHeight) {
                mNeededWidth = neededWidth;
                mNeededHeight = neededHeight;
                requestLayout();
            } else {
                invalidate();
            }
        }
    }

    protected class CurFPSThread extends Thread {
        private boolean mInterrupt = false;
        private final Handler mHandler;
        private final String mFpsPath;

        public CurFPSThread(Handler handler, String path){
            mHandler=handler;
            this.mFpsPath = path;
        }

        public void interrupt() {
            mInterrupt = true;
        }

        @Override
        public void run() {
            try {
                while (!mInterrupt) {
                    int interval = getPollingInterval();
                    sleep(interval);
                    String fpsVal = DisplayFeaturesFpsService.readOneLine(this.mFpsPath);
                    mHandler.sendMessage(mHandler.obtainMessage(1, fpsVal));
                }
            } catch (InterruptedException ignored) { }
        }
    }

    private int getPollingInterval() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        String str = prefs.getString(DisplayFeaturesConfig.DISPLAYFEATURES_FPS_PERIODICITY_KEY, "500");
        try {
            return Integer.parseInt(str);
        } catch (Exception e) {
            return 500;
        }
    }

    private int getPositionGravity() {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        String pos = prefs.getString(DisplayFeaturesConfig.DISPLAYFEATURES_FPS_POSITION_KEY, "top_right");
        if ("top_left".equals(pos)) {
            return Gravity.TOP | Gravity.START;
        } else if ("bottom_right".equals(pos)) {
            return Gravity.BOTTOM | Gravity.END;
        } else if ("bottom_left".equals(pos)) {
            return Gravity.BOTTOM | Gravity.START;
        }
        return Gravity.TOP | Gravity.END;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        mConfig = DisplayFeaturesConfig.getInstance(this);
        mFpsPath = mConfig.getFpsPath();

        mWindowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        mView = new FPSView(this);
        mParams = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_SECURE_SYSTEM_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT);
        mParams.gravity = getPositionGravity();
        mParams.y = 50;
        mParams.setTitle("FPS Info");

        startThread();

        mDreamManager = IDreamManager.Stub.asInterface(
                ServiceManager.checkService(DreamService.DREAM_SERVICE));
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(mConfig.ACTION_FPS_SETTINGS_CHANGED);
        registerReceiver(mServiceReceiver, filter, Context.RECEIVER_EXPORTED);

        mWindowManager.addView(mView, mParams);

        final SharedPreferences sharedPrefs = PreferenceManager.getDefaultSharedPreferences(this);
        sharedPrefs.edit().putBoolean(mConfig.PREF_KEY_FPS_STATE, true).commit();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        stopThread();
        mWindowManager.removeView(mView);
        mView = null;
        unregisterReceiver(mServiceReceiver);

        final SharedPreferences sharedPrefs = PreferenceManager.getDefaultSharedPreferences(this);
        sharedPrefs.edit().remove(mConfig.PREF_KEY_FPS_STATE).commit();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private static String readOneLine(String path) {
        BufferedReader br;
        String line;
        try {
            br = new BufferedReader(new FileReader(path), 512);
            try {
                line = br.readLine();
            } finally {
                br.close();
            }
        } catch (Exception e) {
            return null;
        }
        return line;
    }

    private final BroadcastReceiver mServiceReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_ON.equals(action)) {
                if (!isDozeMode()) {
                    startThread();
                    mView.setVisibility(View.VISIBLE);
                }
            } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                mView.setVisibility(View.GONE);
                stopThread();
            } else if (mConfig.ACTION_FPS_SETTINGS_CHANGED.equals(action)) {
                if (mView != null && mParams != null) {
                    mParams.gravity = getPositionGravity();
                    mWindowManager.updateViewLayout(mView, mParams);
                }
            }
        }
    };

    private boolean isDozeMode() {
        try {
            if (mDreamManager != null && mDreamManager.isDreaming()) {
                return true;
            }
        } catch (RemoteException e) {
            return false;
        }
        return false;
    }

    private void startThread() {
        if (mView == null) return;
        Log.d(TAG, "started CurFPSThread");
        mCurFPSThread = new CurFPSThread(mView.mCurFPSHandler, mFpsPath);
        mCurFPSThread.start();
        broadcastServiceState(true);
    }

    private void stopThread() {
        if (mCurFPSThread != null && mCurFPSThread.isAlive()) {
            Log.d(TAG, "stopping CurFPSThread");
            mCurFPSThread.interrupt();
            try {
                mCurFPSThread.join();
            } catch (InterruptedException ignored) { }
        }
        mCurFPSThread = null;
        broadcastServiceState(false);
    }

    private void broadcastServiceState(boolean started) {
        Intent intent = new Intent(mConfig.ACTION_FPS_SERVICE_CHANGED);
        intent.putExtra(mConfig.EXTRA_FPS_STATE, started);
        intent.setFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY);
        try {
            sendBroadcastAsUser(intent, UserHandle.CURRENT);
        } catch (Exception e) {
            sendBroadcast(intent);
        }
    }
}
