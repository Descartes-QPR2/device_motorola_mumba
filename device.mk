#
# SPDX-FileCopyrightText: The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#

# AAPT
PRODUCT_AAPT_CONFIG := normal
PRODUCT_AAPT_PREF_CONFIG := xxhdpi

# API Level
BOARD_SHIPPING_API_LEVEL := 202404
PRODUCT_SHIPPING_API_LEVEL := 36

# Boot animation
TARGET_SCREEN_HEIGHT := 2400
TARGET_SCREEN_WIDTH := 1080

# Dex-pre-opt exclusions
$(call add-product-dex-preopt-module-config,MotoSignatureApp,disable)

# Display
TARGET_SCREEN_DENSITY := 390

# GameBar Performance Overlay
PRODUCT_PACKAGES += \
    GameBar \
    init.gamebar.rc

# FM
TARGET_HAS_FM := true

PRODUCT_PACKAGES += \
    FM2

# Init
PRODUCT_PACKAGES += \
    init.mmi.overlay.rc \
    init.vendor.st21nfc.rc \
    init.mumba.parts.rc \
    init.oem.fingerprint2.sh

# Audio
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/configs/audio/audio_module_config_primary.xml:$(TARGET_COPY_OUT_VENDOR)/etc/audio/audio_module_config_primary.xml \
    $(LOCAL_PATH)/configs/audio/sku_parrot/resourcemanager_parrot_qrd.xml:$(TARGET_COPY_OUT_VENDOR)/etc/audio/sku_parrot/resourcemanager_parrot_qrd.xml \
    $(LOCAL_PATH)/configs/audio/sku_parrotlite/resourcemanager_parrot_qrd.xml:$(TARGET_COPY_OUT_VENDOR)/etc/audio/sku_parrotlite/resourcemanager_parrot_qrd.xml \
    $(LOCAL_PATH)/configs/audio/usecaseKvManager.xml:$(TARGET_COPY_OUT_VENDOR)/etc/usecaseKvManager.xml

# Keylayout
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/configs/keylayout/double-tap.kl:$(TARGET_COPY_OUT_VENDOR)/usr/keylayout/double-tap.kl

# Parts
PRODUCT_PACKAGES += \
    MumbaParts

# Game mode
PRODUCT_PACKAGES += \
    MumbaGameMode

# Display features
PRODUCT_PACKAGES += \
    DisplayFeatures

# Camera
$(call soong_config_set,libcameraservice,ext_lib,//$(LOCAL_PATH):libcameraservice_extension.mumba)

# Overlays
PRODUCT_PACKAGES += \
    FrameworksResDevice \
    SettingsResDevice \
    SystemUIResDevice

# NFC
TARGET_USES_ST_NFC := true

DEVICE_NON_NFC_SKUS := b d

PRODUCT_COPY_FILES += \
$(foreach sku, $(DEVICE_NON_NFC_SKUS), \
    $(LOCAL_PATH)/configs/permissions/unavail.android.hardware.nfc.xml:$(TARGET_COPY_OUT_ODM)/etc/permissions/sku_$(sku)/unavail.android.hardware.nfc.xml)

# Perf
TARGET_PERF_VARIANT := parrotlite

# Power HAL
$(call soong_config_set,qtipower,tap_to_wake_node,/sys/class/touchscreen/primary/gesture)

# Soong namespaces
PRODUCT_SOONG_NAMESPACES += \
    $(LOCAL_PATH)

# VINTF
ODM_MANIFEST_SKUS += b d dn dne n ne
ODM_MANIFEST_B_FILES := \
    $(LOCAL_PATH)/configs/vintf/sku/manifest_b.xml \
    device/motorola/sm6450-common/configs/vintf/manifest_parrot_ss.xml
ODM_MANIFEST_D_FILES := $(LOCAL_PATH)/configs/vintf/sku/manifest_d.xml
ODM_MANIFEST_DN_FILES := $(LOCAL_PATH)/configs/vintf/sku/manifest_dn.xml
ODM_MANIFEST_DNE_FILES := $(LOCAL_PATH)/configs/vintf/sku/manifest_dne.xml
ODM_MANIFEST_N_FILES := \
    $(LOCAL_PATH)/configs/vintf/sku/manifest_n.xml \
    device/motorola/sm6450-common/configs/vintf/manifest_parrot_ss.xml
ODM_MANIFEST_NE_FILES := \
    $(LOCAL_PATH)/configs/vintf/sku/manifest_ne.xml \
    device/motorola/sm6450-common/configs/vintf/manifest_parrot_ss.xml

# Inherit from motorola sm6450-common
$(call inherit-product, device/motorola/sm6450-common/common.mk)

# Vendor
$(call inherit-product, vendor/motorola/mumba/mumba-vendor.mk)

# Dolby
$(call inherit-product-if-exists, hardware/dolby/dolby.mk)

# Wi-Fi
TARGET_WIFI_VARIANTS := adrastea

# SurfaceFlinger
$(call soong_config_set,surfaceflinger,frame_rate_category_high,120)
$(call soong_config_set,surfaceflinger,frame_rate_category_min,60)

# MotCamera
$(call inherit-product-if-exists, vendor/motorola/mumba-motcamera/mumba-motcamera-vendor.mk)
