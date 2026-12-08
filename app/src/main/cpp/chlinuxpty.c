#define _GNU_SOURCE
#include <jni.h>
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/ioctl.h>
#include <sys/stat.h>
#include <sys/types.h>
#include <sys/wait.h>
#include <termios.h>
#include <unistd.h>

static void close_inherited_fds(void) {
    DIR *dir = opendir("/proc/self/fd");
    if (dir != NULL) {
        int dir_fd = dirfd(dir);
        struct dirent *entry;
        while ((entry = readdir(dir)) != NULL) {
            if (entry->d_name[0] == '.') continue;
            int fd = atoi(entry->d_name);
            if (fd > 2 && fd != dir_fd) {
                close(fd);
            }
        }
        closedir(dir);
    } else {
        long max_fd = sysconf(_SC_OPEN_MAX);
        if (max_fd < 0 || max_fd > 4096) max_fd = 1024;
        for (int fd = 3; fd < (int)max_fd; fd++) {
            close(fd);
        }
    }
}

static char **jstring_array_to_c(JNIEnv *env, jobjectArray arr) {
    if (arr == NULL) {
        return (char **)calloc(1, sizeof(char *));
    }
    jsize len = (*env)->GetArrayLength(env, arr);
    char **res = (char **)calloc((size_t)len + 1, sizeof(char *));
    if (!res) return NULL;
    for (jsize i = 0; i < len; i++) {
        jstring jstr = (jstring)(*env)->GetObjectArrayElement(env, arr, i);
        if (jstr != NULL) {
            const char *utf = (*env)->GetStringUTFChars(env, jstr, NULL);
            if (utf != NULL) {
                res[i] = strdup(utf);
                (*env)->ReleaseStringUTFChars(env, jstr, utf);
            }
            (*env)->DeleteLocalRef(env, jstr);
        }
    }
    res[len] = NULL;
    return res;
}

static void free_c_array(char **arr) {
    if (!arr) return;
    for (size_t i = 0; arr[i] != NULL; i++) {
        free(arr[i]);
    }
    free(arr);
}

JNIEXPORT jint JNICALL
Java_com_chlinux_app_jni_NativePty_createSubprocess(
    JNIEnv *env,
    jclass clazz,
    jstring jcmd,
    jstring jcwd,
    jobjectArray jargs,
    jobjectArray jenvVars,
    jintArray jprocessIdOut,
    jint rows,
    jint cols
) {
    (void)clazz;
    if (jcmd == NULL) return -1;

    const char *cmd_utf = (*env)->GetStringUTFChars(env, jcmd, NULL);
    if (!cmd_utf) return -1;
    char *cmd = strdup(cmd_utf);
    (*env)->ReleaseStringUTFChars(env, jcmd, cmd_utf);

    char *cwd = NULL;
    if (jcwd != NULL) {
        const char *cwd_utf = (*env)->GetStringUTFChars(env, jcwd, NULL);
        if (cwd_utf) {
            cwd = strdup(cwd_utf);
            (*env)->ReleaseStringUTFChars(env, jcwd, cwd_utf);
        }
    }

    char **argv = jstring_array_to_c(env, jargs);
    char **envp = jstring_array_to_c(env, jenvVars);

    int ptm = open("/dev/ptmx", O_RDWR | O_CLOEXEC);
    if (ptm < 0) {
        int err = errno;
        free(cmd);
        free(cwd);
        free_c_array(argv);
        free_c_array(envp);
        return -err;
    }

    if (grantpt(ptm) != 0 || unlockpt(ptm) != 0) {
        int err = errno;
        close(ptm);
        free(cmd);
        free(cwd);
        free_c_array(argv);
        free_c_array(envp);
        return -err;
    }

    char devname[128];
    memset(devname, 0, sizeof(devname));
    if (ptsname_r(ptm, devname, sizeof(devname)) != 0) {
        int err = errno;
        close(ptm);
        free(cmd);
        free(cwd);
        free_c_array(argv);
        free_c_array(envp);
        return -err;
    }

    struct termios tios;
    if (tcgetattr(ptm, &tios) == 0) {
        tios.c_iflag |= IUTF8;
        tios.c_iflag &= ~(IXON | IXOFF);
        tcsetattr(ptm, TCSANOW, &tios);
    }

    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_row = (unsigned short)(rows > 0 ? rows : 24);
    ws.ws_col = (unsigned short)(cols > 0 ? cols : 80);
    ioctl(ptm, TIOCSWINSZ, &ws);

    pid_t pid = fork();
    if (pid < 0) {
        int err = errno;
        close(ptm);
        free(cmd);
        free(cwd);
        free_c_array(argv);
        free_c_array(envp);
        return -err;
    }

    if (pid == 0) {
        sigset_t signals_to_unblock;
        sigfillset(&signals_to_unblock);
        sigprocmask(SIG_UNBLOCK, &signals_to_unblock, NULL);

        signal(SIGPIPE, SIG_DFL);
        signal(SIGINT, SIG_DFL);
        signal(SIGQUIT, SIG_DFL);
        signal(SIGTSTP, SIG_DFL);
        signal(SIGTTIN, SIG_DFL);
        signal(SIGTTOU, SIG_DFL);
        signal(SIGCHLD, SIG_DFL);

        close(ptm);
        setsid();

        int pts = open(devname, O_RDWR);
        if (pts < 0) {
            _exit(126);
        }

        ioctl(pts, TIOCSCTTY, 0);

        if (tcgetattr(pts, &tios) == 0) {
            tios.c_iflag |= IUTF8;
            tcsetattr(pts, TCSANOW, &tios);
        }
        ioctl(pts, TIOCSWINSZ, &ws);

        dup2(pts, STDIN_FILENO);
        dup2(pts, STDOUT_FILENO);
        dup2(pts, STDERR_FILENO);
        if (pts > 2) close(pts);

        close_inherited_fds();

        if (cwd != NULL && cwd[0] != '\0') {
            if (chdir(cwd) != 0) {
                chdir("/");
            }
        }

        if (envp != NULL && envp[0] != NULL) {
            clearenv();
            for (size_t i = 0; envp[i] != NULL; i++) {
                putenv(envp[i]);
            }
        }

        if (argv == NULL || argv[0] == NULL) {
            char *fallback_argv[2] = { cmd, NULL };
            execvp(cmd, fallback_argv);
        } else {
            execvp(cmd, argv);
        }

        fprintf(stderr, "ChLinux PTY exec failed for '%s': %s\r\n", cmd, strerror(errno));
        _exit(127);
    }

    if (jprocessIdOut != NULL && (*env)->GetArrayLength(env, jprocessIdOut) > 0) {
        jint pid_val = (jint)pid;
        (*env)->SetIntArrayRegion(env, jprocessIdOut, 0, 1, &pid_val);
    }

    free(cmd);
    free(cwd);
    free_c_array(argv);
    free_c_array(envp);

    return (jint)ptm;
}

JNIEXPORT jint JNICALL
Java_com_chlinux_app_jni_NativePty_setPtyWindowSize(
    JNIEnv *env,
    jclass clazz,
    jint fd,
    jint rows,
    jint cols,
    jint cellWidth,
    jint cellHeight
) {
    (void)env;
    (void)clazz;
    if (fd < 0) return -1;
    struct winsize ws;
    memset(&ws, 0, sizeof(ws));
    ws.ws_row = (unsigned short)(rows > 0 ? rows : 24);
    ws.ws_col = (unsigned short)(cols > 0 ? cols : 80);
    ws.ws_xpixel = (unsigned short)(cols * (cellWidth > 0 ? cellWidth : 0));
    ws.ws_ypixel = (unsigned short)(rows * (cellHeight > 0 ? cellHeight : 0));
    if (ioctl(fd, TIOCSWINSZ, &ws) != 0) {
        return -errno;
    }
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_chlinux_app_jni_NativePty_readPty(
    JNIEnv *env,
    jclass clazz,
    jint fd,
    jbyteArray jbuffer,
    jint maxLen
) {
    (void)clazz;
    if (fd < 0 || jbuffer == NULL || maxLen <= 0) return -1;
    jsize arrLen = (*env)->GetArrayLength(env, jbuffer);
    if (maxLen > arrLen) maxLen = arrLen;

    unsigned char stack_buf[4096];
    unsigned char *buf = (maxLen <= (jint)sizeof(stack_buf))
        ? stack_buf
        : (unsigned char *)malloc((size_t)maxLen);
    if (!buf) return -ENOMEM;

    ssize_t n;
    do {
        n = read(fd, buf, (size_t)maxLen);
    } while (n < 0 && errno == EINTR);

    if (n > 0) {
        (*env)->SetByteArrayRegion(env, jbuffer, 0, (jsize)n, (const jbyte *)buf);
    }

    int err = errno;
    if (buf != stack_buf) free(buf);

    if (n < 0) {
        if (err == EIO || err == EBADF) return 0;
        return -err;
    }
    return (jint)n;
}

JNIEXPORT jint JNICALL
Java_com_chlinux_app_jni_NativePty_writePty(
    JNIEnv *env,
    jclass clazz,
    jint fd,
    jbyteArray jdata,
    jint offset,
    jint length
) {
    (void)clazz;
    if (fd < 0 || jdata == NULL || length <= 0) return -1;
    jsize arrLen = (*env)->GetArrayLength(env, jdata);
    if (offset < 0 || offset + length > arrLen) return -EINVAL;

    jbyte *bytes = (*env)->GetByteArrayElements(env, jdata, NULL);
    if (!bytes) return -ENOMEM;

    ssize_t total = 0;
    while (total < length) {
        ssize_t written = write(fd, bytes + offset + total, (size_t)(length - total));
        if (written < 0) {
            if (errno == EINTR) continue;
            int err = errno;
            (*env)->ReleaseByteArrayElements(env, jdata, bytes, JNI_ABORT);
            return total > 0 ? (jint)total : -err;
        }
        total += written;
    }

    (*env)->ReleaseByteArrayElements(env, jdata, bytes, JNI_ABORT);
    return (jint)total;
}

JNIEXPORT jint JNICALL
Java_com_chlinux_app_jni_NativePty_waitFor(
    JNIEnv *env,
    jclass clazz,
    jint pid
) {
    (void)env;
    (void)clazz;
    if (pid <= 0) return -1;
    int status = 0;
    pid_t res;
    do {
        res = waitpid((pid_t)pid, &status, 0);
    } while (res < 0 && errno == EINTR);

    if (res < 0) return -1;
    if (WIFEXITED(status)) return WEXITSTATUS(status);
    if (WIFSIGNALED(status)) return -WTERMSIG(status);
    return 0;
}

JNIEXPORT jint JNICALL
Java_com_chlinux_app_jni_NativePty_sendSignal(
    JNIEnv *env,
    jclass clazz,
    jint pid,
    jint sig
) {
    (void)env;
    (void)clazz;
    if (pid <= 0) return -1;
    kill(-(pid_t)pid, sig);
    return kill((pid_t)pid, sig);
}

JNIEXPORT void JNICALL
Java_com_chlinux_app_jni_NativePty_closeFd(
    JNIEnv *env,
    jclass clazz,
    jint fd
) {
    (void)env;
    (void)clazz;
    if (fd >= 0) {
        close(fd);
    }
}

JNIEXPORT jstring JNICALL
Java_com_chlinux_app_jni_NativePty_getPtsName(
    JNIEnv *env,
    jclass clazz,
    jint fd
) {
    (void)clazz;
    if (fd < 0) return NULL;
    char devname[128];
    memset(devname, 0, sizeof(devname));
    if (ptsname_r(fd, devname, sizeof(devname)) != 0) {
        return NULL;
    }
    return (*env)->NewStringUTF(env, devname);
}
