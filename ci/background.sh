for link in https://www.douyu.com/9999 https://live.bilibili.com/21144080; do
  echo "BG ===== $link"
  python3 ci/background.py "$PWD/new.apk" "$link"
done
