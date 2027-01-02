#define _GNU_SOURCE
#include <errno.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/wait.h>
#include <unistd.h>

static int fail;
static void check(int ok, const char *name) { printf("%s %s\n", ok ? "PASS" : "FAIL", name); if (!ok) fail = 1; }

int main(void) {
    printf("VA48_PID %d\n", (int)getpid());
    void *p47 = (void *)0x800000000000ULL;     /* 2^47 */
    void *p48 = (void *)0x1000000000000ULL;   /* 2^48 */
    size_t len = 2 * 4096;

    errno = 0;
    void *a = mmap(p47, len, PROT_READ | PROT_WRITE,
                   MAP_PRIVATE | MAP_ANONYMOUS | MAP_FIXED, -1, 0);
    printf("VA48_MMAP_2_47 ptr=%p errno=%d\n", a, errno);
    check(a == p47, "VA48_MMAP_2_47");

    errno = 0;
    void *b = mmap(p48, 4096, PROT_READ | PROT_WRITE,
                   MAP_PRIVATE | MAP_ANONYMOUS | MAP_FIXED, -1, 0);
    printf("VA48_MMAP_2_48 ptr=%p errno=%d\n", b, errno);
    check(b == MAP_FAILED && (errno == EINVAL || errno == ENOMEM), "VA48_MMAP_2_48_REJECTED");

    if (a == p47) {
        volatile unsigned char *x = (volatile unsigned char *)a;
        x[0] = 0x11; x[4096] = 0x22;
        check(x[0] == 0x11 && x[4096] == 0x22, "VA48_WRITE_READ");

        errno = 0;
        int rc = mprotect(a, len, PROT_READ);
        printf("VA48_MPROTECT_R ro_rc=%d errno=%d\n", rc, errno);
        check(rc == 0, "VA48_MPROTECT_READ");
        rc = mprotect(a, len, PROT_READ | PROT_WRITE);
        printf("VA48_MPROTECT_RW rw_rc=%d errno=%d\n", rc, errno);
        check(rc == 0, "VA48_MPROTECT_RW");
        x[0] = 0x33;
        check(x[0] == 0x33, "VA48_WRITE_AFTER_MPROTECT");

        x[0] = 0x44;
        pid_t pid = fork();
        if (pid == 0) {
            volatile unsigned char *c = (volatile unsigned char *)a;
            int ok = c[0] == 0x44;
            c[0] = 0x99;                 /* COW */
            x[4096] = 0x77;              /* second COW page */
            printf("VA48_FORK child_pid=%d saw=%#x after_write=%#x\n", (int)getpid(), 0x44, c[0]);
            _exit(ok && c[0] == 0x99 ? 0 : 43);
        }
        int st = 0; waitpid(pid, &st, 0);
        int childok = WIFEXITED(st) && WEXITSTATUS(st) == 0;
        printf("VA48_FORK status=%d child_wifexited=%d child_rc=%d\n", st, WIFEXITED(st), WEXITSTATUS(st));
        check(childok && x[0] == 0x44, "VA48_FORK_COW_PARENT_SEES_ORIGINAL");
        printf("VA48_COW parent[0]=%#x child_page_second_field=%#x\n", x[0], x[4096]);
        munmap(a, len);
    }

    printf("VA48_RESULT %s\n", fail ? "FAIL" : "PASS");
    return fail ? 1 : 0;
}
