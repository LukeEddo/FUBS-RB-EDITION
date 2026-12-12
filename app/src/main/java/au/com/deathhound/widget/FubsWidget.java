<?xml version="1.0" encoding="utf-8"?>
<FrameLayout
    xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="#000000">

    <ImageView
        android:id="@+id/widget_image"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:scaleType="fitXY"
        android:contentDescription="FUBS BC Edition" />

    <TextView android:id="@+id/stale"
        android:layout_width="match_parent" android:layout_height="wrap_content"
        android:layout_gravity="center" android:gravity="center"
        android:background="#FF890010" android:textColor="#FFFFFFFF"
        android:textSize="22sp" android:textStyle="bold"
        android:text="DATA OUTDATED" android:visibility="visible" />
</FrameLayout>
