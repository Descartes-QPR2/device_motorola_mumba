#
# SPDX-FileCopyrightText: The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#

# Inherit from those products. Most specific first.
$(call inherit-product, $(SRC_TARGET_DIR)/product/core_64_bit_only.mk)
$(call inherit-product, $(SRC_TARGET_DIR)/product/full_base_telephony.mk)

# Inherit from mumba device
$(call inherit-product, device/motorola/mumba/device.mk)

# Inherit some common Lunaris stuff.
$(call inherit-product, vendor/lineage/config/common_full_phone.mk)

PRODUCT_NAME := lineage_mumba
PRODUCT_DEVICE := mumba
PRODUCT_MANUFACTURER := motorola
PRODUCT_BRAND := motorola
PRODUCT_MODEL := motorola moto g57 power

PRODUCT_BUILD_PROP_OVERRIDES += \
    BuildDesc="mumba_g-user 17 A171WAAM-A171-ST2.1 933d2 release-keys" \
    DeviceName=mumba \
    DeviceProduct=mumba_g \
    SystemDevice=mumba \
    SystemName=mumba_g

PRODUCT_GMS_CLIENTID_BASE := android-motorola

# Lunaris
LUNARIS_BUILD_TYPE := OFFICIAL
WITH_GMS := true
TARGET_SUPPORTS_QUICK_TAP := false
TARGET_FACE_UNLOCK_SUPPORTED := true
TARGET_SUPPORTED_REFRESH_RATES := 60,90,120

# Performance
TARGET_OPTIMIZED_DEXOPT := true

# X Reality Engine
USE_REALITY_ENGINE := true

# Maintainer
PRODUCT_SYSTEM_PROPERTIES += \
    ro.lunaris.maintainer=NoEscape.exe
