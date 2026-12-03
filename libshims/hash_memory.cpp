/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

// Android 17 libc++ exports std::__hash_memory(), which the Android 16
// platform libc++ only has as an inline helper. Provide it for the
// Android 17 MotCamera postproc client using the same implementation.

#include <cstddef>
#include <functional>

_LIBCPP_BEGIN_NAMESPACE_STD

__attribute__((visibility("default"))) size_t __hash_memory(const void* ptr, size_t size) noexcept {
    return __murmur2_or_cityhash<size_t>()(ptr, size);
}

_LIBCPP_END_NAMESPACE_STD
