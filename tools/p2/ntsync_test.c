#define _GNU_SOURCE
#include <errno.h>
#include <fcntl.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/wait.h>
#include <unistd.h>

struct ntsync_sem_args { uint32_t count, max; };
struct ntsync_wait_args {
    uint64_t timeout;
    uint64_t objs;
    uint32_t count;
    uint32_t index;
    uint32_t flags;
    uint32_t owner;
    uint32_t alert;
    uint32_t pad;
};
#define NTSYNC_IOC_CREATE_SEM   _IOW ('N', 0x80, struct ntsync_sem_args)
#define NTSYNC_IOC_WAIT_ANY     _IOWR('N', 0x82, struct ntsync_wait_args)
#define NTSYNC_IOC_SEM_RELEASE  _IOWR('N', 0x81, uint32_t)
#define NTSYNC_IOC_SEM_READ     _IOR ('N', 0x8b, struct ntsync_sem_args)

static int fail;
static void check(int ok, const char *n) { printf("%s %s\n", ok ? "PASS" : "FAIL", n); if (!ok) fail = 1; }

int main(void) {
    int fd = open("/dev/ntsync", O_RDWR | O_CLOEXEC);
    printf("NTSYNC_OPEN fd=%d errno=%d\n", fd, errno);
    check(fd >= 0, "NTSYNC_OPEN");
    if (fd < 0) return 1;

    struct ntsync_sem_args a = { .count = 1, .max = 2 };
    int sem = ioctl(fd, NTSYNC_IOC_CREATE_SEM, &a);
    printf("NTSYNC_CREATE_SEM fd=%d errno=%d\n", sem, errno);
    check(sem >= 0, "NTSYNC_CREATE_SEM");
    if (sem < 0) return 1;

    struct ntsync_sem_args r = {0};
    int rc = ioctl(sem, NTSYNC_IOC_SEM_READ, &r);
    printf("NTSYNC_SEM_READ rc=%d count=%u max=%u errno=%d\n", rc, r.count, r.max, errno);
    check(rc == 0 && r.count == 1 && r.max == 2, "NTSYNC_SEM_READ_INITIAL");

    int objs[1] = { sem };
    struct ntsync_wait_args w = { .timeout = 0, .objs = (uint64_t)(uintptr_t)objs,
                                  .count = 1, .index = 0, .flags = 0, .owner = 0 };
    errno = 0; rc = ioctl(fd, NTSYNC_IOC_WAIT_ANY, &w);
    printf("NTSYNC_WAIT_READY rc=%d index=%u errno=%d\n", rc, w.index, errno);
    check(rc == 0, "NTSYNC_WAIT_READY");
    r.count = r.max = 0;
    ioctl(sem, NTSYNC_IOC_SEM_READ, &r);
    printf("NTSYNC_SEM_AFTER_WAIT count=%u max=%u\n", r.count, r.max);
    check(r.count == 0, "NTSYNC_SEM_DECREMENTED");

    /* blocking wait in child; parent releases after 200 ms */
    struct ntsync_sem_args b = { .count = 0, .max = 2 };
    int sem2 = ioctl(fd, NTSYNC_IOC_CREATE_SEM, &b);
    check(sem2 >= 0, "NTSYNC_CREATE_SEM2");
    int objs2[1] = { sem2 };
    pid_t pid = fork();
    if (pid == 0) {
        struct ntsync_wait_args cw = { .timeout = UINT64_MAX, .objs = (uint64_t)(uintptr_t)objs2,
                                       .count = 1, .index = 0, .flags = 0, .owner = 0 };
        errno = 0; int crc = ioctl(fd, NTSYNC_IOC_WAIT_ANY, &cw);
        printf("NTSYNC_CHILD_WAIT_RETURNED rc=%d errno=%d\n", crc, errno);
        _exit(crc == 0 ? 0 : 45);
    }
    usleep(200000);
    uint32_t one = 1;
    errno = 0; rc = ioctl(sem2, NTSYNC_IOC_SEM_RELEASE, &one);
    printf("NTSYNC_RELEASE rc=%d errno=%d\n", rc, errno);
    check(rc == 0, "NTSYNC_SEM_RELEASE");
    int st = 0; waitpid(pid, &st, 0);
    printf("NTSYNC_CHILD status=%d exited=%d rc=%d\n", st, WIFEXITED(st), WIFEXITED(st) ? WEXITSTATUS(st) : -1);
    check(WIFEXITED(st) && WEXITSTATUS(st) == 0, "NTSYNC_WAKE_CROSS_PROCESS");
    r.count = r.max = 0; ioctl(sem2, NTSYNC_IOC_SEM_READ, &r);
    check(r.count == 0, "NTSYNC_SEM_CONSUMED");

    printf("NTSYNC_RESULT %s\n", fail ? "FAIL" : "PASS");
    return fail ? 1 : 0;
}
