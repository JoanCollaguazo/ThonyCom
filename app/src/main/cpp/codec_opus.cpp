#include <jni.h>
#include <opus.h>
#include <android/log.h>

#define ETIQUETA "CodecOpus"

extern "C" JNIEXPORT jlong JNICALL
Java_com_thonywild_thonycom_audio_CodecOpus_crearCodificadorNativo(
        JNIEnv *entorno, jclass clase, jint frecuenciaMuestreo, jint canales, jint bitrateBps) {
    int error = 0;
    OpusEncoder *codificador = opus_encoder_create(frecuenciaMuestreo, canales, OPUS_APPLICATION_VOIP, &error);
    if (error != OPUS_OK || codificador == nullptr) {
        __android_log_print(ANDROID_LOG_ERROR, ETIQUETA, "No se pudo crear el codificador: %d", error);
        return 0;
    }
    opus_encoder_ctl(codificador, OPUS_SET_BITRATE(bitrateBps));
    opus_encoder_ctl(codificador, OPUS_SET_INBAND_FEC(1));
    opus_encoder_ctl(codificador, OPUS_SET_PACKET_LOSS_PERC(10));
    return reinterpret_cast<jlong>(codificador);
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_thonywild_thonycom_audio_CodecOpus_crearDecodificadorNativo(
        JNIEnv *entorno, jclass clase, jint frecuenciaMuestreo, jint canales) {
    int error = 0;
    OpusDecoder *decodificador = opus_decoder_create(frecuenciaMuestreo, canales, &error);
    if (error != OPUS_OK || decodificador == nullptr) {
        __android_log_print(ANDROID_LOG_ERROR, ETIQUETA, "No se pudo crear el decodificador: %d", error);
        return 0;
    }
    return reinterpret_cast<jlong>(decodificador);
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_thonywild_thonycom_audio_CodecOpus_codificarNativo(
        JNIEnv *entorno, jclass clase, jlong puntero, jshortArray pcm, jint numeroMuestras) {
    auto *codificador = reinterpret_cast<OpusEncoder *>(puntero);
    if (codificador == nullptr) {
        return nullptr;
    }

    jshort *muestras = entorno->GetShortArrayElements(pcm, nullptr);
    unsigned char bufferSalida[4000];
    int bytesCodificados = opus_encode(
            codificador, reinterpret_cast<opus_int16 *>(muestras), numeroMuestras,
            bufferSalida, sizeof(bufferSalida));
    entorno->ReleaseShortArrayElements(pcm, muestras, JNI_ABORT);

    if (bytesCodificados < 0) {
        __android_log_print(ANDROID_LOG_ERROR, ETIQUETA, "Error al codificar: %d", bytesCodificados);
        return nullptr;
    }
    jbyteArray resultado = entorno->NewByteArray(bytesCodificados);
    entorno->SetByteArrayRegion(resultado, 0, bytesCodificados, reinterpret_cast<jbyte *>(bufferSalida));
    return resultado;
}

extern "C" JNIEXPORT jshortArray JNICALL
Java_com_thonywild_thonycom_audio_CodecOpus_decodificarNativo(
        JNIEnv *entorno, jclass clase, jlong puntero, jbyteArray datos, jint tamanoTrama) {
    auto *decodificador = reinterpret_cast<OpusDecoder *>(puntero);
    if (decodificador == nullptr) {
        return nullptr;
    }

    jbyte *bytesEntrada = datos != nullptr ? entorno->GetByteArrayElements(datos, nullptr) : nullptr;
    jsize longitud = datos != nullptr ? entorno->GetArrayLength(datos) : 0;

    auto *muestrasSalida = new opus_int16[tamanoTrama];
    int muestrasDecodificadas = opus_decode(
            decodificador,
            bytesEntrada != nullptr ? reinterpret_cast<unsigned char *>(bytesEntrada) : nullptr,
            longitud, muestrasSalida, tamanoTrama, 0);

    if (bytesEntrada != nullptr) {
        entorno->ReleaseByteArrayElements(datos, bytesEntrada, JNI_ABORT);
    }

    if (muestrasDecodificadas < 0) {
        delete[] muestrasSalida;
        __android_log_print(ANDROID_LOG_ERROR, ETIQUETA, "Error al decodificar: %d", muestrasDecodificadas);
        return nullptr;
    }
    jshortArray resultado = entorno->NewShortArray(muestrasDecodificadas);
    entorno->SetShortArrayRegion(resultado, 0, muestrasDecodificadas, muestrasSalida);
    delete[] muestrasSalida;
    return resultado;
}

extern "C" JNIEXPORT void JNICALL
Java_com_thonywild_thonycom_audio_CodecOpus_liberarCodificadorNativo(
        JNIEnv *entorno, jclass clase, jlong puntero) {
    opus_encoder_destroy(reinterpret_cast<OpusEncoder *>(puntero));
}

extern "C" JNIEXPORT void JNICALL
Java_com_thonywild_thonycom_audio_CodecOpus_liberarDecodificadorNativo(
        JNIEnv *entorno, jclass clase, jlong puntero) {
    opus_decoder_destroy(reinterpret_cast<OpusDecoder *>(puntero));
}
