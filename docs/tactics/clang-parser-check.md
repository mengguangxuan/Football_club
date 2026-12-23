# CLang 两端解析复现实验

版本、结论和样例编号见[审查记录](clang-tactics-audit.md)。Linux 下从 football 根目录运行。需要本地 references/rcssserver 和 references/librcsc，以及 CMake、C++20、Flex、Bison、Boost.System、Zlib 和开发头文件。构建写入临时目录，未启动服务器、版本协商、网络收发或球员决策。

每行独立测试，编号从 1 开始。预期末行为 `36 34 14 13`，依次为输入条数、服务端解析成功且有消息、客户端解析成功且有消息、客户端 info 含至少一个 token。中间可能有第三方调试输出。非空不代表完整或可执行。样例 28 用于探测命名指令的语法处理。

```bash
set -eu
work=$(mktemp -d)
cat >"$work/pair.cpp" <<'CPP'
#include <rcss/clang/clangmsg.h>
#include <rcss/clang/clangmsgbuilder.h>
#include <rcss/clang/clangparser.h>
#include <rcsc/clang/clang_parser.h>
#include <rcsc/clang/clang_info_message.h>
#include <iostream>
#include <sstream>

int main() {
    int n = 0, accepted = 0, parsed = 0, nonempty = 0;
    std::string line;
    while (std::getline(std::cin, line)) {
        rcss::clang::MsgBuilder builder;
        rcss::clang::Parser server(builder);
        std::cout << ++n << " ";
        if (server.parse(line.c_str()) != 0 || !builder.getMsg()) {
            std::cout << "server rejected\n";
            continue;
        }
        ++accepted;
        std::ostringstream wire;
        builder.getMsg()->print(wire);
        rcsc::CLangParser client;
        if (!client.parse(wire.str()) || !client.message()) {
            std::cout << "client rejected\n";
            continue;
        }
        ++parsed;
        auto info = dynamic_cast<const rcsc::CLangInfoMessage*>(client.message().get());
        if (info && !info->tokens().empty()) ++nonempty;
        std::cout << wire.str() << " -> ";
        client.message()->print(std::cout) << '\n';
    }
    std::cout << n << " " << accepted << " " << parsed << " " << nonempty << '\n';
}
CPP
cat >"$work/cases.txt" <<'CASES'
(info (6000 (true) (do our {1} (mark {2 3}))))
(info (6000 (true) (dont our {1} (mark {0}))))
(info (6000 (true) (do opp {1} (htype 1))))
(info (6000 (true) (do our {1} (hold))))
(info (6000 (true) (do our {1} (bto {2 3}))))
(info (6000 (true) (do our {1} (pass {2}))))
(info (6000 (true) (do our {1} (pos (pt 0 0)))))
(info (6000 (bowner our {1}) (do our {1} (hold))))
(info (6000 (and (true) (false)) (do our {1} (hold))))
(advice (6000 (true) (do our {1} (hold))))
(info (clear))
(info (6000 (false) (do our {2} (hold) (mark {4}))))
(info (6000 (true) (do our {1})))
(info (6000 (true) (do our {1} (mark {2}))))extra
(info (6000 (ppos our {2 3 4} 1 2 (rec (pt -5 -5) (pt 5 5))) (do our {6} (markl {9}))))
(info (6000 (bpos (rec (pt -5 -5 (pt ball)) (pt 5 5 (pt ball)))) (do our {2} (intercept))))
(define (definec "press" (bowner opp {9})))
(define (definerule ROne direc ((bowner opp {9}) (do our {2} (mark {9})))))
(rule (on ROne))
(define (definerule RTwo direc ((true) ((bowner opp {9}) (do our {2} (mark {9}))) ((bowner opp {8}) (do our {3} (mark {8}))))))
(info (6000 (true) (do our {2} (hold)) (dont our {2} (hold))))
(info (6000 (true) (do our {99} (mark {42}))))
(info (6000 (true) (do our {2} (bto {4 5}) (hold))))
(info (6000 (true) (do our {2} (htype 1)) (do our {3} (htype 2))))
(info (6000 (true) (do our {2} (hold))) (clear))
(info (6000 (true) (do our {2} (mark {5}))) (100 (true) (dont our {2} (mark {5}))))
(define (definerule RPress direc ((bowner opp {9}) (do our {2} (mark {9})) (do our {3} (markl {8})))))
(info (6000 (true) "left"))
(info (6000 (true) (do our {2} (bto (pt ball) {p}))))
(info (6000 (true) (do our {2} (pass (pt 10 15)))))
(info (6000 (true) (do our {2} (shoot))))
(info (6000 (true) (do our {2} (dribble (pt 5 5)))))
(info (6000 (true) (do our {2} (tackle {8}))))
(info (6000 (true) (do our {2} (intercept))))
(info (6000 (true) (do our {2} (markl {9}))))
(info (6000 (true) (do our {2} (home (pt 0 0)))))
CASES
srv=references/rcssserver
client=references/librcsc
lib="$work/build/rcss/clang"
cmake -S "$srv" -B "$work/build" -DCMAKE_BUILD_TYPE=Debug
cmake --build "$work/build" --target RCSSCLangParser -j4
g++ -std=c++20 -I"$srv" -I"$work/build" -I"$client" "$work/pair.cpp" \
  "$client"/rcsc/clang/clang_*.cpp -L"$lib" -Wl,-rpath,"$lib" -lrcssclangparser -o "$work/pair"
"$work/pair" < "$work/cases.txt"
```
