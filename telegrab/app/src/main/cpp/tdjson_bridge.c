/*
 * Thin JNI shim over TDLib's C JSON interface.
 *
 * Strings cross the boundary as UTF-8 byte arrays rather than jstring on
 * purpose: JNI's GetStringUTFChars produces *modified* UTF-8, which encodes
 * characters outside the BMP (emoji, and plenty of them in Telegram messages)
 * as CESU-8 surrogate pairs that TDLib's JSON parser rejects. Byte arrays keep
 * real UTF-8 intact in both directions.
 */
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <android/log.h>

#define LOG_TAG "tdjsonbridge"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

/* TDLib's JSON client API (tdjson). Declared here so no TDLib headers are
 * needed at build time. */
extern int td_create_client_id(void);
extern void td_send(int client_id, const char *request);
extern const char *td_receive(double timeout);
extern const char *td_execute(const char *request);

static char *jbytes_to_cstr(JNIEnv *env, jbyteArray data) {
    if (data == NULL) {
        return NULL;
    }
    jsize len = (*env)->GetArrayLength(env, data);
    char *buf = (char *) malloc((size_t) len + 1);
    if (buf == NULL) {
        LOGE("out of memory for a %d byte request", (int) len);
        return NULL;
    }
    (*env)->GetByteArrayRegion(env, data, 0, len, (jbyte *) buf);
    buf[len] = '\0';
    return buf;
}

static jbyteArray cstr_to_jbytes(JNIEnv *env, const char *s) {
    if (s == NULL) {
        return NULL;
    }
    size_t len = strlen(s);
    jbyteArray arr = (*env)->NewByteArray(env, (jsize) len);
    if (arr == NULL) {
        return NULL;
    }
    (*env)->SetByteArrayRegion(env, arr, 0, (jsize) len, (const jbyte *) s);
    return arr;
}

JNIEXPORT jint JNICALL
Java_com_wordtek_telegrab_tdlib_TdJsonBridge_nativeCreateClientId(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    return (jint) td_create_client_id();
}

JNIEXPORT void JNICALL
Java_com_wordtek_telegrab_tdlib_TdJsonBridge_nativeSend(JNIEnv *env, jobject thiz,
                                                        jint client_id, jbyteArray request) {
    (void) thiz;
    char *req = jbytes_to_cstr(env, request);
    if (req == NULL) {
        return;
    }
    td_send((int) client_id, req);
    free(req);
}

JNIEXPORT jbyteArray JNICALL
Java_com_wordtek_telegrab_tdlib_TdJsonBridge_nativeReceive(JNIEnv *env, jobject thiz,
                                                           jdouble timeout) {
    (void) thiz;
    /* The returned buffer is owned by TDLib and is valid only until the next
     * td_receive/td_execute on this thread, so it is copied immediately. */
    const char *res = td_receive((double) timeout);
    return cstr_to_jbytes(env, res);
}

JNIEXPORT jbyteArray JNICALL
Java_com_wordtek_telegrab_tdlib_TdJsonBridge_nativeExecute(JNIEnv *env, jobject thiz,
                                                            jbyteArray request) {
    (void) thiz;
    char *req = jbytes_to_cstr(env, request);
    if (req == NULL) {
        return NULL;
    }
    const char *res = td_execute(req);
    free(req);
    return cstr_to_jbytes(env, res);
}
