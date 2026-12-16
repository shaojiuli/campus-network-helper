package cn.campus.helper;
public class UssFormTest {
 public static void main(String[] args)throws Exception{
    if(args.length>0){System.out.print(UssForm.INSPECT);return;}
    assert UssForm.allowed(true,false,false,0,100);
    assert !UssForm.allowed(false,false,false,0,100);
    assert !UssForm.allowed(true,true,true,100,101);
    assert UssForm.allowed(true,false,true,100,15100);
    assert !UssForm.allowed(false,true,true,100,500000);
    assert UssForm.eligible(true,false,0,100);
    assert !UssForm.eligible(false,false,0,100);
    assert !UssForm.eligible(true,true,0,100);
    assert !UssForm.eligible(true,false,1,300000);
    assert UssForm.eligible(true,false,1,300001);
    assert new String(UssForm.body("test+1","a&b= %","1234"),"UTF-8").equals("foo=&bar=&checkcode=1234&account=test%2B1&password=a%26b%3D+%25&code=");
    try{UssForm.body("x","x","");throw new AssertionError();}catch(IllegalArgumentException expected){}
    System.out.println("Login policy & encoding passed");
 }
}
