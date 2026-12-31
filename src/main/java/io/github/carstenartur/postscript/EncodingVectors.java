package io.github.carstenartur.postscript;

/** Per-interpreter identities, independent of the language level's visible names. */
final class EncodingVectors {
    final PsArray standard=StandardEncoding.create();
    final PsArray latin=Latin1Encoding.create();

    void install(Interpreter.State state){
        install(state,"StandardEncoding",standard);
        install(state,"ISOLatin1Encoding",latin);
    }

    private static void install(Interpreter.State state,String key,PsArray vector){
        state.readOnlyObjects.add(vector);
        state.globalObjects.add(vector);
        state.system.put(key,vector);
    }
}
