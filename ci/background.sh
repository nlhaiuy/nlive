for link in https://live.bilibili.com/21144080 https://www.douyu.com/9999; do
  echo "BG ===== $link"
  python3 ci/background.py "$PWD/new.apk" "$link"
done
