LOCAL_PATH:= $(call my-dir)
include $(CLEAR_VARS)
LOCAL_LDLIBS := -llog
LOCAL_MODULE := local-socket
LOCAL_SRC_FILES := local-socket.cpp
LOCAL_CPPFLAGS += -O3 -flto=thin -ffunction-sections -fdata-sections -fvisibility=hidden -fvisibility-inlines-hidden -fno-exceptions -fno-rtti
LOCAL_LDFLAGS += -flto=thin -Wl,--gc-sections -Wl,--icf=safe -Wl,-O2
include $(BUILD_SHARED_LIBRARY)
