for name in old new; do
  for link in https://live.bilibili.com/21144080 https://www.douyu.com/9999; do
    echo "BG ===== $name $link"
    python3 ci/background.py "$PWD/$name.apk" "$link"
  done
done
