(function(){
  var D=$DATA,T=window.__taxi=window.__taxi||{steg:0,tid:0},q=function(s){return document.querySelector(s)};
  function felt(e,v){Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(e,v);['input','keyup','change'].forEach(function(n){e.dispatchEvent(new Event(n,{bubbles:true}))})}
  function enter(e){var k=new Event('keyup',{bubbles:true});Object.defineProperty(k,'keyCode',{value:13});Object.defineProperty(k,'which',{value:13});e.dispatchEvent(k)}
  var hoved=q('#bnrBookingMainContainer'),tlf=q('#bnrBookingPhoneNumber'),fra=q('#bnrBookingFrom input'),til=q('#bnrBookingTo input');
  if(!hoved||!tlf||!fra||!til||!window.google||!google.maps||!google.maps.places)return 'venter';
  if(!T.ryddet){T.ryddet=1;
    for(var e=hoved;e&&e!==document.body;e=e.parentElement)[].forEach.call(e.parentElement.children,function(x){if(x!==e&&!/^(SCRIPT|STYLE|LINK)$/.test(x.tagName)&&!x.contains(hoved))x.style.setProperty('display','none','important')});
    if(D[4]){['click','mousedown','touchstart','touchend','pointerdown'].forEach(function(n){document.addEventListener(n,function(x){if(x.target.closest&&x.target.closest('#bnrSubmitBooking')){x.stopImmediatePropagation();x.preventDefault()}},true)})}
  }
  var na=Date.now();
  if(T.steg===0){felt(tlf,D[0]);var n=q('#bnrBookingNameInput');if(n)felt(n,D[1]);T.steg=1;T.tid=na;return 'venter'}
  if(T.steg===1){felt(fra,D[2]);enter(fra);T.steg=2;T.tid=na;return 'venter'}
  if(T.steg===2){if(na-T.tid<2500)return 'venter';felt(til,D[3]);enter(til);T.steg=3;T.tid=na;return 'venter'}
  if(T.steg===3){if(na-T.tid<2500)return 'venter';T.steg=4}
  var k=q('#bnrSubmitBooking'),p=q('#bnrBookingPrice');
  if(!fra.value||!til.value||!k||k.classList.contains('inactive')||k.classList.contains('hide'))return 'venter';
  k.style.setProperty('display','none','important');document.body.style.background='#fff';hoved.scrollIntoView();
  return 'klar:'+(p?p.innerText.replace(/\D/g,''):'');
})()
