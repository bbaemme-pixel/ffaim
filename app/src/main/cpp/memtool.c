// memtool: helper root, dipanggil via `su -c libmemtool.so`. Baca/tulis /proc/<pid>/mem.
#define _GNU_SOURCE
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <errno.h>
#include <stdint.h>
#include <ctype.h>
#include <dirent.h>
#include <sys/uio.h>

static pid_t find_pid(const char *pkg) {
    DIR *d = opendir("/proc"); if (!d) return -1;
    struct dirent *e; pid_t found = -1;
    while ((e = readdir(d))) {
        if (!isdigit((unsigned char)e->d_name[0])) continue;
        char path[64]; snprintf(path, sizeof(path), "/proc/%s/cmdline", e->d_name);
        FILE *f = fopen(path, "r"); if (!f) continue;
        char buf[256] = {0}; size_t n = fread(buf, 1, sizeof(buf)-1, f); fclose(f);
        if (n > 0 && strcmp(buf, pkg) == 0) { found = (pid_t)atoi(e->d_name); break; }
    }
    closedir(d); return found;
}
static uint64_t find_base(pid_t pid, const char *lib) {
    char path[64]; snprintf(path, sizeof(path), "/proc/%d/maps", pid);
    FILE *f = fopen(path, "r"); if (!f) return 0;
    char line[512]; uint64_t base = 0;
    while (fgets(line, sizeof(line), f)) {
        if (strstr(line, lib)) {
            char *dash = strchr(line, '-'); if (!dash) continue;
            *dash = 0; uint64_t lo = strtoull(line, NULL, 16);
            if (base == 0 || lo < base) base = lo;
        }
    }
    fclose(f); return base;
}
static ssize_t mread(pid_t pid, uint64_t a, void *b, size_t n) {
    struct iovec l = { b, n }, r = { (void*)(uintptr_t)a, n };
    return process_vm_readv(pid, &l, 1, &r, 1, 0);
}
static ssize_t mwrite(pid_t pid, uint64_t a, const void *b, size_t n) {
    struct iovec l = { (void*)b, n }, r = { (void*)(uintptr_t)a, n };
    return process_vm_writev(pid, &l, 1, &r, 1, 0);
}
int main(void) {
    setvbuf(stdout, NULL, _IOLBF, 0);
    char line[1024];
    while (fgets(line, sizeof(line), stdin)) {
        size_t L = strlen(line);
        while (L && (line[L-1]=='\n'||line[L-1]=='\r')) line[--L]=0;
        if (!L) continue;
        char pkg[128], lib[128];
        unsigned long long pa, base, o1, o2, o3, o4, mx;
        float f1,f2,f3,f4;
        if (sscanf(line, "pid %127s", pkg) == 1) printf("%d\n", find_pid(pkg));
        else if (sscanf(line, "base %llu %127s", &pa, lib) == 2) printf("%llu\n", (unsigned long long)find_base((pid_t)pa, lib));
        else if (!strncmp(line, "r64 ", 4)) {
            if (sscanf(line+4, "%llu %llu", &pa, &o1) == 2) {
                uint64_t v=0; if (mread((pid_t)pa, o1, &v, 8)==8) printf("%llu\n",(unsigned long long)v); else printf("ERR %d\n",errno);
            } else printf("ERR fmt\n");
        }
        else if (!strncmp(line, "r32 ", 4)) {
            if (sscanf(line+4, "%llu %llu", &pa, &o1) == 2) {
                int32_t v=0; if (mread((pid_t)pa, o1, &v, 4)==4) printf("%d\n", v); else printf("ERR %d\n", errno);
            } else printf("ERR fmt\n");
        }
        else if (!strncmp(line, "rf32 ", 5)) {
            if (sscanf(line+5, "%llu %llu", &pa, &o1) == 2) {
                float v=0; if (mread((pid_t)pa, o1, &v, 4)==4) printf("%.6g\n", v); else printf("ERR %d\n", errno);
            } else printf("ERR fmt\n");
        }
        else if (!strncmp(line, "rvec3 ", 6)) {
            if (sscanf(line+6, "%llu %llu", &pa, &o1) == 2) {
                float v[3]={0}; if (mread((pid_t)pa, o1, v, 12)==12) printf("%.6g %.6g %.6g\n",v[0],v[1],v[2]); else printf("ERR %d\n",errno);
            } else printf("ERR fmt\n");
        }
        else if (!strncmp(line, "wf32 ", 5)) {
            if (sscanf(line+5, "%llu %llu %f", &pa, &o1, &f1) == 3) {
                if (mwrite((pid_t)pa, o1, &f1, 4)==4) printf("OK\n"); else printf("ERR %d\n", errno);
            } else printf("ERR fmt\n");
        }
        else if (!strncmp(line, "wquat ", 6)) {
            if (sscanf(line+6, "%llu %llu %f %f %f %f", &pa, &o1, &f1, &f2, &f3, &f4) == 6) {
                float q[4]={f1,f2,f3,f4};
                if (mwrite((pid_t)pa, o1, q, 16)==16) printf("OK\n"); else printf("ERR %d\n", errno);
            } else printf("ERR fmt\n");
        }
        else if (!strncmp(line, "local ", 6)) {
            if (sscanf(line+6, "%llu %llu %llu %llu %llu %llu %llu", &pa, &base, &o1, &o2, &o3, &o4, &mx) == 7) {
                uint64_t lp=0;
                if (mread((pid_t)pa, base+o1, &lp, 8)!=8 || !lp) { printf("ERR\n"); continue; }
                float pos[3]={0}; int32_t team=0; float hp=0;
                mread((pid_t)pa, lp+o2, pos, 12); mread((pid_t)pa, lp+o3, &team, 4); mread((pid_t)pa, lp+o4, &hp, 4);
                printf("%.6g %.6g %.6g %d %.6g\n", pos[0], pos[1], pos[2], team, hp);
            } else printf("ERR fmt\n");
        }
        else if (!strncmp(line, "entities ", 9)) {
            if (sscanf(line+9, "%llu %llu %llu %llu %llu %llu %llu", &pa, &base, &o1, &o2, &o3, &o4, &mx) == 7) {
                uint64_t list=0;
                if (mread((pid_t)pa, base+o1, &list, 8)!=8 || !list) { printf("0\n"); continue; }
                int32_t cnt=0; uint64_t items=0;
                if (mread((pid_t)pa, list+0x18, &cnt, 4)!=4) { printf("0\n"); continue; }
                if (mread((pid_t)pa, list+0x10, &items, 8)!=8) { printf("0\n"); continue; }
                if (cnt<0) cnt=0; if ((unsigned long long)cnt > mx) cnt=(int32_t)mx;
                printf("%d\n", cnt);
                for (int i=0; i<cnt; i++) {
                    uint64_t e=0;
                    if (mread((pid_t)pa, items+(uint64_t)i*8, &e, 8)!=8 || !e) { printf("-\n"); continue; }
                    float pos[3]={0}; int32_t team=0; float hp=0;
                    mread((pid_t)pa, e+o2, pos, 12); mread((pid_t)pa, e+o3, &team, 4); mread((pid_t)pa, e+o4, &hp, 4);
                    printf("%.6g %.6g %.6g %d %.6g\n", pos[0], pos[1], pos[2], team, hp);
                }
            } else printf("0\n");
        }
        else if (!strncmp(line, "camq ", 5)) {
            if (sscanf(line+5, "%llu %llu %llu %llu", &pa, &base, &o1, &o2) == 4) {
                uint64_t cam=0; float q[4]={0};
                if (mread((pid_t)pa, base+o1, &cam, 8)!=8 || !cam) { printf("ERR\n"); continue; }
                if (mread((pid_t)pa, cam+o2, q, 16)!=16) { printf("ERR\n"); continue; }
                printf("%.6g %.6g %.6g %.6g\n", q[0], q[1], q[2], q[3]);
            } else printf("ERR\n");
        }
        else if (!strcmp(line, "quit")) break;
        else printf("ERR unknown\n");
    }
    return 0;
}
