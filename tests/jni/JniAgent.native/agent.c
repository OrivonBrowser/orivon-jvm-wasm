#include <jvmti.h>
#include <stdio.h>
#include <string.h>
static int loaded; static jvmtiEnv *ti;
static void JNICALL prepared(jvmtiEnv *t, JNIEnv *env, jthread th, jclass k) { loaded++; }
static void JNICALL vminit(jvmtiEnv *t, JNIEnv *env, jthread th) {
    printf("VMInit\n"); fflush(stdout);
    jclass c = (*env)->FindClass(env, "JniAgent");
}
JNIEXPORT jint JNICALL Agent_OnLoad(JavaVM *vm, char *options, void *r) {
    printf("Agent_OnLoad %s\n", options ? options : "-"); fflush(stdout);
    if ((*vm)->GetEnv(vm, (void **)&ti, JVMTI_VERSION_1_2) != JNI_OK) { printf("no jvmti\n"); return JNI_ERR; }
    jvmtiCapabilities c; memset(&c, 0, sizeof c); c.can_tag_objects = 1; c.can_generate_method_entry_events = 0;
    printf("caps %d\n", (*ti)->AddCapabilities(ti, &c));
    jvmtiEventCallbacks cb; memset(&cb, 0, sizeof cb); cb.ClassPrepare = prepared; cb.VMInit = vminit;
    (*ti)->SetEventCallbacks(ti, &cb, sizeof cb);
    (*ti)->SetEventNotificationMode(ti, JVMTI_ENABLE, JVMTI_EVENT_CLASS_PREPARE, NULL);
    (*ti)->SetEventNotificationMode(ti, JVMTI_ENABLE, JVMTI_EVENT_VM_INIT, NULL);
    return JNI_OK;
}
JNIEXPORT void JNICALL Agent_OnUnload(JavaVM *vm) { printf("Agent_OnUnload\n"); fflush(stdout); }
JNIEXPORT jint JNICALL Java_JniAgent_count(JNIEnv *env, jclass k) { jint n = 0; jclass *cs; (*ti)->GetLoadedClasses(ti, &n, &cs); (*ti)->Deallocate(ti, (unsigned char *)cs); return n; }
