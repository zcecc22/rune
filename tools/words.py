#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Prints app/src/main/assets/words: the commonest English words, and shell commands.

tools/words.py en_US_wordlist.combined.gz > app/src/main/assets/words

The list is AOSP's (Apache 2.0), from dictionaries/ in platform/packages/inputmethods/LatinIME. Each
line is a word and a character for how common it is: 1.15 times as common for each step of AOSP's
scale, three of which make one of ours.
"""
import gzip
import re
import sys

KEPT = 20_000

# As common as words like "forum": enough to be known, not enough to get in the way of English.
COMMAND = 120
COMMANDS = """
adb alias apk apt awk bash bg bin btop cargo cat cd chmod chown clang claude cmake config cp crontab curl cut
dev df diff dig dmesg docker du echo emacs env etc exit export fetch fg fi find fzf gcc gh git gpg gradle
gradlew grep gzip head helm htop init ip java jq js json kill kubectl less lib ln localhost log logs ls lsblk lsof make man
md mkdir mount mv nano nc neovim nginx nmap node npm npx nvim opt passwd pip pnpm ping pkill podman popd ps pull push pushd
pwd py python rebase repo rg rm root rsync scp screen sed sh sort src ssh sshd stash stat stderr stdin stdout su sudo svg
swap sync systemctl systemd tail tar tee tmp tmux touch top tree txt ufw umount uname uniq unzip uptime usr uv var vi vim
vimrc watch wc wget which whoami xargs xml yaml yarn yml zip zsh journalctl checkout commit compose grepped restart status
"""


def main() -> None:
    words: dict[str, int] = {}
    with gzip.open(sys.argv[1], "rt", encoding="utf-8") as file:
        for line in file:
            entry = re.match(r" word=([^,]+),f=(\d+),flags=([^,]*)", line)
            if not entry or "possibly_offensive=true" in line or "offensive" in entry[3]:
                continue
            word, common = entry[1].replace("'", "").lower(), int(entry[2])
            if re.fullmatch("[a-z]{1,30}", word) and common:
                words[word] = max(words.get(word, 0), common)
    kept = dict(sorted(words.items(), key=lambda item: (-item[1], item[0]))[:KEPT])
    for command in COMMANDS.split():
        kept[command] = max(kept.get(command, 0), COMMAND)
    for word in sorted(kept):
        print(word + chr(33 + kept[word] // 3))


main()
