#include <jni.h>
#include <sys/auxv.h>
#include <asm/hwcap.h>

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_playmark_NativeEmbedder_hasDotProduct(JNIEnv*, jobject) {
    return (getauxval(AT_HWCAP) & HWCAP_ASIMDDP) != 0;
}
