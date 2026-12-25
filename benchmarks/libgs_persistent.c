#define _POSIX_C_SOURCE 200809L
#include <ghostscript/iapi.h>
#include <stdio.h>
#include <stdlib.h>
#include <time.h>
#include <string.h>

static double now(void) {
    struct timespec t;
    if (clock_gettime(CLOCK_MONOTONIC, &t)) exit(2);
    return t.tv_sec * 1000.0 + t.tv_nsec / 1000000.0;
}
int main(int argc, char **argv) {
    if (argc != 5 && argc != 7) return 2;
    int warmup=argc==7?atoi(argv[5]):100, measurements=argc==7?atoi(argv[6]):100;
    if(warmup<0||measurements<=0||warmup>10000||measurements>10000)return 2;
    /* Dimensions and translation supplied from fixture DSC bounding box.
       Paths restricted to the generated benchmark corpus. */
    if (strpbrk(argv[1], "()\\") || strpbrk(argv[2], "()\\")) return 2;
    void *gs = NULL;
    int rc = gsapi_new_instance(&gs, NULL), code = 0;
    if (rc < 0) return 1;
    char geometry[80], output[4096], script[8192];
    if (snprintf(geometry,sizeof geometry,"-g%s",argv[3]) >= (int)sizeof geometry ||
        snprintf(output,sizeof output,"-sOutputFile=%s",argv[2]) >= (int)sizeof output ||
        snprintf(script,sizeof script,"save /benchsave exch def %s translate (%s) run benchsave restore",argv[4],argv[1]) >= (int)sizeof script) return 2;
    char permit[4096];
    if(snprintf(permit,sizeof permit,"--permit-file-read=%s",argv[1]) >= (int)sizeof permit)return 2;
    char *args[]={"libgs",permit,"-q","-dSAFER","-dNOPAUSE","-dFIXEDMEDIA","-sDEVICE=png16m","-r72","-dGraphicsAlphaBits=4","-dTextAlphaBits=4",geometry,output,"-dBATCH"};
    rc=gsapi_set_arg_encoding(gs,GS_ARG_ENCODING_UTF8);
    if(rc>=0)rc=gsapi_init_with_args(gs,(int)(sizeof args/sizeof args[0]),args);
    if(rc>=0) {
        for(int i=-warmup;i<measurements;i++){
            double start=now();
            rc=gsapi_run_string(gs,script,0,&code);
            double elapsed=now()-start;
            if(rc<0||code<0)break;
            if(i>=0)printf("%d\t%.6f\n",i,elapsed);
        }
    }
    gsapi_exit(gs);
    gsapi_delete_instance(gs);
    if(rc<0||code<0){fprintf(stderr,"libgs rc=%d code=%d\n",rc,code);return 1;}
    return 0;
}
