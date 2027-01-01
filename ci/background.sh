git_links="https://live.bilibili.com/21144080 https://www.douyu.com/9999"
for name in old new; do
  for link in $git_links; do
    echo "BG ===== $name $link"
    python3 ci/background.py "$PWD/$name.apk" "$link"
  done
done
