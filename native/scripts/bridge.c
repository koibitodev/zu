#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <time.h>
#include <string.h>
#include "quickjs.h"

typedef struct { JNIEnv *env; jobject host; jmethodID call; int64_t deadline; } Bridge;
static int64_t now(void) {
    struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t);
    return (int64_t)t.tv_sec * 1000 + t.tv_nsec / 1000000;
}
static int interrupt(JSRuntime *rt, void *opaque) {
    return now() >= ((Bridge *)opaque)->deadline;
}
static jbyteArray bytes(JNIEnv *e, const char *s, size_t n) {
    jbyteArray a = (*e)->NewByteArray(e, (jsize)n);
    if (a && n) (*e)->SetByteArrayRegion(e, a, 0, (jsize)n, (const jbyte *)s);
    return a;
}
static JSValue rpc(JSContext *ctx, JSValueConst self, int argc, JSValueConst *argv) {
    Bridge *b = JS_GetContextOpaque(ctx); JNIEnv *e = b->env;
    if (argc != 2 || !JS_IsString(argv[0]) || !JS_IsString(argv[1]))
        return JS_ThrowTypeError(ctx, "Invalid API call");
    if (now() >= b->deadline) return JS_ThrowInternalError(ctx, "Execution timed out");
    size_t an, pn;
    const char *a = JS_ToCStringLen(ctx, &an, argv[0]);
    const char *p = JS_ToCStringLen(ctx, &pn, argv[1]);
    if (!a || !p || an > 128 || pn > 2097152) {
        if (a) JS_FreeCString(ctx,a); if (p) JS_FreeCString(ctx,p);
        return JS_ThrowTypeError(ctx,"API argument too large");
    }
    jbyteArray aa=bytes(e,a,an), pp=bytes(e,p,pn);
    JS_FreeCString(ctx,a); JS_FreeCString(ctx,p);
    jbyteArray result = NULL;
    if (aa && pp && !(*e)->ExceptionCheck(e))
        result = (*e)->CallObjectMethod(e,b->host,b->call,aa,pp);
    if (aa) (*e)->DeleteLocalRef(e,aa); if (pp) (*e)->DeleteLocalRef(e,pp);
    if ((*e)->ExceptionCheck(e)) { (*e)->ExceptionClear(e); return JS_ThrowInternalError(ctx,"Host API failed"); }
    if (!result) return JS_ThrowInternalError(ctx,"Host API returned nothing");
    jsize len=(*e)->GetArrayLength(e,result);
    jbyte *raw=(*e)->GetByteArrayElements(e,result,NULL);
    JSValue value=raw ? JS_NewStringLen(ctx,(const char *)raw,len) : JS_EXCEPTION;
    if (raw) (*e)->ReleaseByteArrayElements(e,result,raw,JNI_ABORT);
    (*e)->DeleteLocalRef(e,result);
    return value;
}
JNIEXPORT jbyteArray JNICALL Java_app_hxreborn_extension_zarchiver_scripts_ScriptEngine_evaluate(
        JNIEnv *e, jclass cls, jobject host, jbyteArray code) {
    jclass type=(*e)->GetObjectClass(e,host);
    jmethodID call=(*e)->GetMethodID(e,type,"rpc","([B[B)[B");
    (*e)->DeleteLocalRef(e,type);
    if (!call) return NULL;
    Bridge b={e,host,call,now()+5000};
    JSRuntime *rt=JS_NewRuntime();
    if (!rt) return bytes(e,"Could not allocate QuickJS",strlen("Could not allocate QuickJS"));
    JS_SetMemoryLimit(rt,32*1024*1024);
    JS_SetMaxStackSize(rt,512*1024);
    JS_SetInterruptHandler(rt,interrupt,&b);
    JSContext *ctx=JS_NewContext(rt);
    if (!ctx) { JS_FreeRuntime(rt); return bytes(e,"Could not allocate context",strlen("Could not allocate context")); }
    JS_SetContextOpaque(ctx,&b);
    JSValue global=JS_GetGlobalObject(ctx);
    JS_SetPropertyStr(ctx,global,"__zuRpc",JS_NewCFunction(ctx,rpc,"__zuRpc",2));
    JS_FreeValue(ctx,global);
    jsize len=(*e)->GetArrayLength(e,code);
    jbyte *raw=(*e)->GetByteArrayElements(e,code,NULL);
    char *source=raw ? malloc((size_t)len+1) : NULL;
    if (source) { memcpy(source,raw,len); source[len]=0; }
    if (raw) (*e)->ReleaseByteArrayElements(e,code,raw,JNI_ABORT);
    JSValue value=source ? JS_Eval(ctx,source,len,"script.js",JS_EVAL_TYPE_GLOBAL) : JS_EXCEPTION;
    free(source);
    JSContext *jobctx=ctx;
    if (!JS_IsException(value)) {
        int job;
        while ((job=JS_ExecutePendingJob(rt,&jobctx))>0 && now()<b.deadline) {}
        if (job<0) { JS_FreeValue(ctx,value); value=JS_EXCEPTION; }
        else if (now()>=b.deadline) { JS_FreeValue(ctx,value); value=JS_ThrowInternalError(ctx,"Execution timed out"); jobctx=ctx; }
    }
    jbyteArray result=NULL;
    if (JS_IsException(value)) {
        JSValue error=JS_GetException(jobctx);
        size_t n; const char *s=JS_ToCStringLen(jobctx,&n,error);
        result=s?bytes(e,s,n):bytes(e,"Script execution failed",strlen("Script execution failed"));
        if(s)JS_FreeCString(jobctx,s);
        JS_FreeValue(jobctx,error);
    } else result=bytes(e,"",0);
    JS_FreeValue(ctx,value); JS_FreeContext(ctx); JS_FreeRuntime(rt);
    return result;
}
