// (1.0.5) See module.modulemap. resolv.h maps res_ninit & co. to
// res_9_* by macro; Swift sees only the res_9_* names.
#include <sys/types.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <arpa/nameser.h>
#include <resolv.h>
